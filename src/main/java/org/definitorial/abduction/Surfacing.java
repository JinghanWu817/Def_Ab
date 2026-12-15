package org.definitorial.abduction;

import org.definitorial.abduction.syntax.*;
import java.util.*;

/** The ALCI surfacing rules from the prototype's InferencerALCOI, applied to a reduced literal. */
final class Surfacing {
    private Surfacing() {}

    record Existential(Formula source, Formula backward, Formula content, Formula residual) {
        List<Formula> anchors() { return List.of(source, backward, content); }
    }

    // C ⊔ ∃r.(literal ⊔ D): X keeps the whole filler and the backwards link to ¬C.
    static Existential existential(Formula restriction, Formula literal, List<Formula> outside, AtomicConcept witness) {
        Formula role = restriction.getSubFormulas().get(0);
        Formula filler = restriction.getSubFormulas().get(1);
        Formula sourceConcept = outside.isEmpty() ? TopConcept.getInstance() : new Negation(new Or(outside));
        var source = new ArrayList<>(outside);
        source.add(new Exists(role, witness));
        Formula backward = new Or(new Negation(witness), new Exists(InverseRole.inverseOf(role), sourceConcept));
        Formula content = new Or(new Negation(witness), filler);
        return new Existential(new Or(source), backward, content, residual(filler, literal, new Negation(witness)));
    }

    static Formula universalResidual(Formula restriction, Formula literal, Formula outside) {
        Formula role = restriction.getSubFormulas().get(0);
        return residual(restriction.getSubFormulas().get(1), literal, new Forall(InverseRole.inverseOf(role), outside));
    }

    private static Formula residual(Formula filler, Formula literal, Formula extra) {
        var rest = new ArrayList<>(Clauses.disjuncts(filler));
        rest.remove(literal);
        rest.add(extra);
        return new Or(rest);
    }

}
