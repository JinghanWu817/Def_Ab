package org.definitorial.abduction;

import org.definitorial.abduction.syntax.*;
import org.definitorial.abduction.syntax.Formula;

import java.util.*;
import java.util.function.BiFunction;

/** The prototype's NNF, simplification and CNF operations, applied until clauses are flat. */
final class Clauses {
    private final SimplifierALCOI simplifier = new SimplifierALCOI();

    List<Formula> normalize(Collection<Formula> formulas) throws CloneNotSupportedException {
        return normalize(formulas, false);
    }

    List<Formula> normalize(Collection<Formula> formulas, boolean allowFactored) throws CloneNotSupportedException {
        var queue = new ArrayDeque<>(simplifier.getClauses(new ArrayList<>(formulas)));
        var clauses = new LinkedHashSet<Formula>();
        while (!queue.isEmpty()) {
            Formula f = simplifier.getSimplifiedForm(queue.removeFirst());
            if (f instanceof And) queue.addAll(f.getSubFormulas());
            else if (f instanceof Or && f.getSubFormulas().stream().anyMatch(And.class::isInstance)) {
                var parts = simplifier.splitDisjunction(f, allowFactored);
                if (parts.size() == 1 && parts.get(0).equals(f)) clauses.add(f);
                else queue.addAll(parts);
            } else if (f != TopConcept.getInstance()) clauses.add(f);
        }
        return new ArrayList<>(clauses);
    }

    List<Formula> rename(List<Formula> input, Map<AtomicConcept, AtomicConcept> aliases, boolean allowFactored) throws CloneNotSupportedException {
        return normalize(input.stream().map(f -> substitute(f, true,
                (name, positive) -> aliases.getOrDefault(name, name))).toList(), allowFactored);
    }

    List<Formula> replaceWithBottom(List<Formula> input, Set<AtomicConcept> empty, boolean allowFactored) throws CloneNotSupportedException {
        return normalize(input.stream().map(f -> substitute(f, true,
                (name, positive) -> empty.contains(name) ? BottomConcept.getInstance() : name)).toList(), allowFactored);
    }

    static List<Formula> disjuncts(Formula f) {
        return f instanceof Or ? f.getSubFormulas() : List.of(f);
    }

    static Set<AtomicConcept> names(Collection<Formula> formulas) {
        var names = new LinkedHashSet<AtomicConcept>();
        var queue = new ArrayDeque<>(formulas);
        while (!queue.isEmpty()) {
            Formula f = queue.pop();
            if (f instanceof AtomicConcept c) names.add(c);
            else queue.addAll(f.getSubFormulas());
        }
        return names;
    }

    // Substitution applies separately to every occurrence, including mixed polarities.
    static Formula substitute(Formula f, boolean positive, BiFunction<AtomicConcept, Boolean, Formula> value) {
        if (f instanceof AtomicConcept c) return value.apply(c, positive);
        List<Formula> args = f.getSubFormulas();
        if (f instanceof Negation) return new Negation(substitute(args.get(0), !positive, value));
        if (f instanceof Exists) return new Exists(args.get(0), substitute(args.get(1), positive, value));
        if (f instanceof Forall) return new Forall(args.get(0), substitute(args.get(1), positive, value));
        if (f instanceof And || f instanceof Or) {
            var changed = args.stream().map(a -> substitute(a, positive, value)).toList();
            return f instanceof And ? new And(changed) : new Or(changed);
        }
        return f;
    }
}
