package org.definitorial.abduction;

import org.definitorial.abduction.syntax.*;
import org.definitorial.abduction.syntax.Formula;
import org.semanticweb.owlapi.model.*;

import java.util.*;

/** Lossless boundary between OWL entities and the prototype's string-valued atoms. */
final class OwlCodec {
    private final OWLDataFactory data;
    private final String freshBase;

    OwlCodec(OWLDataFactory data, Set<IRI> occupied) {
        this.data = data;
        int index = 0;
        String base;
        do {
            base = "urn:definitorial-abduction:fresh:" + index++ + "#";
        } while (hasPrefix(occupied, base));
        freshBase = base;
    }

    private static boolean hasPrefix(Set<IRI> iris, String prefix) {
        return iris.stream().anyMatch(iri -> iri.toString().startsWith(prefix));
    }

    static AtomicConcept name(IRI iri) { return new AtomicConcept("<" + iri + ">"); }

    List<Formula> read(Set<OWLLogicalAxiom> axioms) {
        var result = new ArrayList<Formula>();
        for (var ax : axioms.stream().sorted().toList()) {
            Collection<OWLSubClassOfAxiom> inclusions;
            if (ax instanceof OWLSubClassOfAxiom a) inclusions = List.of(a);
            else if (ax instanceof OWLEquivalentClassesAxiom a) inclusions = a.asOWLSubClassOfAxioms();
            else if (ax instanceof OWLDisjointClassesAxiom a) inclusions = a.asOWLSubClassOfAxioms();
            else if (ax instanceof OWLObjectPropertyDomainAxiom a) inclusions = List.of(a.asOWLSubClassOfAxiom());
            else if (ax instanceof OWLObjectPropertyRangeAxiom a) inclusions = List.of(a.asOWLSubClassOfAxiom());
            else throw new IllegalArgumentException("Outside the ALCI TBox fragment: " + ax);
            for (var a : inclusions) result.add(new Inclusion(read(a.getSubClass()), read(a.getSuperClass())));
        }
        return result;
    }

    private Formula read(OWLClassExpression c) {
        if (c.isOWLThing()) return TopConcept.getInstance();
        if (c.isOWLNothing()) return BottomConcept.getInstance();
        if (c instanceof OWLClass a) return name(a.getIRI());
        if (c instanceof OWLObjectComplementOf n) return new Negation(read(n.getOperand()));
        if (c instanceof OWLObjectIntersectionOf a) return new And(a.operands().map(this::read).toList());
        if (c instanceof OWLObjectUnionOf o) return new Or(o.operands().map(this::read).toList());
        if (c instanceof OWLObjectSomeValuesFrom e) return new Exists(read(e.getProperty()), read(e.getFiller()));
        if (c instanceof OWLObjectAllValuesFrom a) return new Forall(read(a.getProperty()), read(a.getFiller()));
        throw new IllegalArgumentException("Outside the ALCI concept language: " + c);
    }

    private Formula read(OWLObjectPropertyExpression property) {
        var p = property.getNamedProperty();
        if (p.isBuiltIn()) throw new IllegalArgumentException("Outside the ALCI role language: " + property);
        var role = new AtomicRole("<" + p.getIRI() + ">");
        return property.isAnonymous() ? new InverseRole(role) : role;
    }

    Set<OWLAxiom> write(List<Formula> clauses) {
        var axioms = new LinkedHashSet<OWLAxiom>();
        for (var clause : clauses) {
            var left = new ArrayList<OWLClassExpression>();
            var right = new ArrayList<OWLClassExpression>();
            for (var literal : Clauses.disjuncts(clause)) {
                if (literal instanceof Negation) left.add(write(literal.getSubFormulas().get(0)));
                else right.add(write(literal));
            }
            axioms.add(data.getOWLSubClassOfAxiom(intersection(left), union(right)));
        }
        return Set.copyOf(axioms);
    }

    private OWLClassExpression intersection(List<OWLClassExpression> xs) {
        if (xs.isEmpty()) return data.getOWLThing();
        return xs.size() == 1 ? xs.get(0) : data.getOWLObjectIntersectionOf(xs.stream());
    }

    private OWLClassExpression union(List<OWLClassExpression> xs) {
        if (xs.isEmpty()) return data.getOWLNothing();
        return xs.size() == 1 ? xs.get(0) : data.getOWLObjectUnionOf(xs.stream());
    }

    private static IRI original(String token) {
        if (!token.startsWith("<") || !token.endsWith(">"))
            throw new IllegalStateException("Unresolved internal name: " + token);
        return IRI.create(token.substring(1, token.length() - 1));
    }

    OWLClass write(AtomicConcept concept) {
        String token = concept.getText();
        // Input IRIs are bracketed internally. Both generated name kinds share a collision-free namespace.
        IRI iri = token.startsWith("_u") || token.startsWith("Definer_")
                ? IRI.create(freshBase + token) : original(token);
        return data.getOWLClass(iri);
    }

    private OWLClassExpression write(Formula f) {
        if (f == TopConcept.getInstance()) return data.getOWLThing();
        if (f == BottomConcept.getInstance()) return data.getOWLNothing();
        if (f instanceof AtomicConcept a) return write(a);
        var args = f.getSubFormulas();
        if (f instanceof Negation) return data.getOWLObjectComplementOf(write(args.get(0)));
        if (f instanceof And) return intersection(args.stream().map(this::write).toList());
        if (f instanceof Or) return union(args.stream().map(this::write).toList());
        if (f instanceof Exists || f instanceof Forall) {
            Formula r = args.get(0);
            String token = r instanceof InverseRole inverse ? inverse.namedRoleText() : r.getText();
            var p = data.getOWLObjectProperty(original(token));
            var property = r instanceof InverseRole ? p.getInverseProperty() : p;
            var filler = write(args.get(1));
            return f instanceof Exists ? data.getOWLObjectSomeValuesFrom(property, filler)
                                       : data.getOWLObjectAllValuesFrom(property, filler);
        }
        throw new IllegalStateException("Unsupported result expression: " + f);
    }
}
