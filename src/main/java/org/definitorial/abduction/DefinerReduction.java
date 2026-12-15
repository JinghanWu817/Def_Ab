package org.definitorial.abduction;

import org.definitorial.abduction.syntax.AtomicConcept;
import org.definitorial.abduction.syntax.*;
import org.definitorial.abduction.syntax.Formula;

import java.util.*;

/** A-reduction from DefinerIntroALCOI. Caches abbreviations within a pivot only. */
final class DefinerReduction {
    private final Clauses clauses;
    private final Set<AtomicConcept> definers;
    private final Map<Formula, AtomicConcept> cache = new HashMap<>();

    DefinerReduction(Clauses clauses, Set<AtomicConcept> definers) {
        this.clauses = clauses;
        this.definers = definers;
    }

    List<Formula> reduce(AtomicConcept pivot, List<Formula> kb)
            throws CloneNotSupportedException, CyclicCaseException {
        var pending = new ArrayDeque<>(kb);
        var reduced = new ArrayList<Formula>();
        while (!pending.isEmpty()) {
            Formula clause = pending.pop();
            var disjuncts = new ArrayList<>(Clauses.disjuncts(clause));
            var affected = disjuncts.stream().filter(f -> contains(f, pivot)).toList();
            if (affected.isEmpty()) {
                reduced.add(clause);
            } else if (occurs(pivot, clause, true) && occurs(pivot, clause, false)) {
                // Prototype FChecker / Appendix G: check this pivot in one current background clause.
                throw new CyclicCaseException(clause);
            } else if (affected.size() > 1) {
                // Isolate a non-atomic disjunct; retain the other occurrences for the next pass.
                Formula part = affected.stream().filter(DefinerReduction::restriction).findFirst()
                        .orElseThrow(() -> new CyclicCaseException(clause));
                disjuncts.set(disjuncts.indexOf(part), abbreviate(part, pending));
                pending.add(new Or(disjuncts));
            } else {
                Formula part = affected.get(0);
                if (restriction(part)) {
                    Formula filler = part.getSubFormulas().get(1);
                    var hits = Clauses.disjuncts(filler).stream().filter(f -> contains(f, pivot)).toList();
                    if (hits.size() != 1 || !isLiteral(hits.get(0), pivot)) {
                        Formula name = abbreviate(filler, pending);
                        Formula role = part.getSubFormulas().get(0);
                        disjuncts.set(disjuncts.indexOf(part), part instanceof Exists
                                ? new Exists(role, name) : new Forall(role, name));
                        reduced.add(new Or(disjuncts));
                        continue;
                    }
                }
                reduced.add(clause);
            }
        }
        return clauses.normalize(reduced);
    }

    private AtomicConcept abbreviate(Formula expression, Deque<Formula> pending) throws CloneNotSupportedException {
        var existing = cache.get(expression);
        if (existing != null) return existing;
        var name = new AtomicConcept("Definer_" + definers.size());
        cache.put(expression, name);
        definers.add(name);
        pending.addAll(clauses.normalize(List.of(new Inclusion(name, expression))));
        return name;
    }

    // ALCI fragment of FChecker. Negation reverses polarity; restrictions preserve filler polarity.
    private static boolean occurs(AtomicConcept pivot, Formula f, boolean positive) {
        if (f instanceof AtomicConcept c) return positive && c.equals(pivot);
        if (f instanceof Negation) return occurs(pivot, f.getSubFormulas().get(0), !positive);
        if (restriction(f)) return occurs(pivot, f.getSubFormulas().get(1), positive);
        for (var operand : f.getSubFormulas())
            if (occurs(pivot, operand, positive)) return true;
        return false;
    }

    private static boolean contains(Formula f, AtomicConcept pivot) {
        return Clauses.names(List.of(f)).contains(pivot);
    }

    private static boolean restriction(Formula f) { return f instanceof Exists || f instanceof Forall; }

    private static boolean isLiteral(Formula f, AtomicConcept pivot) {
        return f.equals(pivot) || f.equals(new Negation(pivot));
    }
}
