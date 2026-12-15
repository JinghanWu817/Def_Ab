package org.definitorial.abduction;

import org.definitorial.abduction.syntax.*;
import org.definitorial.abduction.syntax.Formula;

import java.util.*;

/** Algorithm 1 over the prototype's clause representation. Each instance owns one run. */
final class Calculus {
    record Pair(List<Formula> hypothesis, List<Formula> extension) {}
    private final Clauses clauses = new Clauses();
    private final Set<AtomicConcept> definers = new LinkedHashSet<>();
    private final Map<AtomicConcept, List<Formula>> anchors = new LinkedHashMap<>();

    Pair explain(List<Formula> background, List<Formula> observation, Set<AtomicConcept> forget)
            throws CloneNotSupportedException, CyclicCaseException {
        var kb = clauses.normalize(background.stream()
                .filter(f -> !Collections.disjoint(Clauses.names(List.of(f)), forget)).toList());
        var hypothesis = clauses.normalize(observation, true);
        var aliases = equivalentNames(background, forget);
        if (!aliases.isEmpty()) {
            kb = clauses.rename(kb, aliases, false);
            hypothesis = clauses.rename(hypothesis, aliases, true);
        }
        var pivots = new LinkedHashSet<>(forget);
        var eliminated = new HashSet<AtomicConcept>();
        while (true) {
            var names = Clauses.names(hypothesis);
            var next = pivots.stream().filter(names::contains).findFirst();
            if (next.isEmpty()) break;
            var pivot = next.get();
            if (!eliminated.add(pivot)) throw new CyclicCaseException(pivot);

            var reduced = new DefinerReduction(clauses, definers).reduce(pivot, kb);
            pivots.addAll(definers);
            Bounds bounds = new Bounds();
            for (Formula clause : reduced) surface(clause, pivot, bounds);

            // Absent bounds give the observation-only purification defaults, bottom and top.
            Formula lower = new Or(bounds.lower);
            Formula upper = new And(bounds.upper);
            hypothesis = clauses.normalize(hypothesis.stream().map(f -> Clauses.substitute(f, true,
                    (name, positive) -> name.equals(pivot) ? (positive ? lower : upper) : name)).toList(), true);

            // Ackermann elimination: every lower bound must imply every upper bound.
            if (!bounds.lower.isEmpty() && !bounds.upper.isEmpty())
                bounds.projected.add(new Inclusion(lower, upper));
            kb = clauses.normalize(bounds.projected);
        }
        var all = new ArrayList<Formula>();
        anchors.values().forEach(all::addAll);
        return new Pair(hypothesis, directAnchors(hypothesis, clauses.normalize(all)));
    }

    // Only plain inclusions between names establish aliases by mutual reachability.
    // A dependency through a restriction or disjunction does not establish subsumption.
    private static Map<AtomicConcept, AtomicConcept> equivalentNames(List<Formula> background, Set<AtomicConcept> forget) {
        var supers = new HashMap<AtomicConcept, Set<AtomicConcept>>();
        var subs = new HashMap<AtomicConcept, Set<AtomicConcept>>();
        for (Formula axiom : background) {
            if (axiom instanceof Inclusion && axiom.getSubFormulas().get(0) instanceof AtomicConcept sub
                    && axiom.getSubFormulas().get(1) instanceof AtomicConcept sup) {
                supers.computeIfAbsent(sub, ignored -> new HashSet<>()).add(sup);
                subs.computeIfAbsent(sup, ignored -> new HashSet<>()).add(sub);
            }
        }
        var aliases = new HashMap<AtomicConcept, AtomicConcept>();
        var processed = new HashSet<AtomicConcept>();
        for (var pivot : forget) {
            if (processed.contains(pivot) || !subs.containsKey(pivot) || !supers.containsKey(pivot)) continue;
            var group = reachable(pivot, supers);
            group.retainAll(reachable(pivot, subs));
            processed.addAll(group);
            if (group.size() < 2) continue;
            // If all names are forgotten, one representative still goes through normal elimination.
            var keep = group.stream().filter(c -> !forget.contains(c)).min(Comparator.naturalOrder())
                    .orElseGet(() -> Collections.min(group));
            for (var name : group)
                if (forget.contains(name) && !name.equals(keep)) aliases.put(name, keep);
        }
        return aliases;
    }

    private static Set<AtomicConcept> reachable(AtomicConcept start, Map<AtomicConcept, Set<AtomicConcept>> edges) {
        var seen = new HashSet<AtomicConcept>();
        var pending = new ArrayDeque<AtomicConcept>();
        pending.add(start);
        while (!pending.isEmpty()) {
            var name = pending.pop();
            if (seen.add(name)) pending.addAll(edges.getOrDefault(name, Set.of()));
        }
        return seen;
    }

    private static final class Bounds {
        final List<Formula> lower = new ArrayList<>();
        final List<Formula> upper = new ArrayList<>();
        final List<Formula> projected = new ArrayList<>();
    }

    private void surface(Formula clause, AtomicConcept pivot, Bounds bounds) {
        var literals = new ArrayList<>(Clauses.disjuncts(clause));
        var affected = literals.stream().filter(f -> Clauses.names(List.of(f)).contains(pivot)).toList();
        if (affected.isEmpty()) {
            bounds.projected.add(clause);
            return;
        }
        if (affected.size() != 1) throw new IllegalStateException("Clause did not reach pivot-reduced form");
        Formula literal = affected.get(0);
        literals.remove(literal);
        Formula outside = new Or(literals);
        if (!(literal instanceof Exists || literal instanceof Forall)) {
            bound(literal, pivot, outside, bounds);
            return;
        }

        Formula filler = literal.getSubFormulas().get(1);
        var pivotLiteral = Clauses.disjuncts(filler).stream().filter(f -> f.equals(pivot) || f.equals(new Negation(pivot)))
                .findFirst().orElseThrow(() -> new IllegalStateException("Unreduced restriction filler"));
        if (literal instanceof Forall) {
            bound(pivotLiteral, pivot, Surfacing.universalResidual(literal, pivotLiteral, outside), bounds);
        } else {
            var witness = new AtomicConcept("_u" + anchors.size());
            var surfaced = Surfacing.existential(literal, pivotLiteral, literals, witness);
            anchors.put(witness, surfaced.anchors());
            bounds.projected.add(surfaced.source());
            bounds.projected.add(surfaced.backward());
            bound(pivotLiteral, pivot, surfaced.residual(), bounds);
        }
    }

    private static void bound(Formula literal, AtomicConcept pivot, Formula residual, Bounds bounds) {
        if (literal.equals(pivot)) bounds.lower.add(new Negation(residual));
        else if (literal.equals(new Negation(pivot))) bounds.upper.add(residual);
        else throw new IllegalStateException("Expected a pivot literal after surfacing");
    }

    static List<Formula> directAnchors(List<Formula> hypothesis, List<Formula> normalized) {
        // Select clauses, not whole witness groups. Never follow dependencies from X.
        var used = Clauses.names(hypothesis);
        used.removeIf(c -> !c.getText().startsWith("_u"));
        if (used.isEmpty()) return List.of();
        return normalized.stream().filter(f -> !Collections.disjoint(used, Clauses.names(List.of(f)))).toList();
    }
}
