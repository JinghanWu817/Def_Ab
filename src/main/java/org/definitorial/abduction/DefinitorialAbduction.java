package org.definitorial.abduction;

import org.definitorial.abduction.syntax.AtomicConcept;
import org.semanticweb.HermiT.ReasonerFactory;
import org.semanticweb.owlapi.apibinding.OWLManager;
import org.semanticweb.owlapi.model.*;
import org.semanticweb.owlapi.model.parameters.Imports;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** OWL API entry point for constructive definitorial abduction (Algorithm 1). */
public final class DefinitorialAbduction {
    private DefinitorialAbduction() {}

    public enum Status {
        EXPLAINED, ALREADY_ENTAILED, INCONSISTENT_BACKGROUND, INCONSISTENT_OBSERVATION,
        INCONSISTENT_EXPLANATION, CYCLIC, VERIFICATION_FAILED, UNVERIFIED
    }

    public record Result(Status status, Set<OWLAxiom> hypothesis, Set<OWLAxiom> extension) {
        public Result {
            hypothesis = Set.copyOf(hypothesis);
            extension = Set.copyOf(extension);
        }
        private static Result withoutPair(Status status) {
            return new Result(status, Set.of(), Set.of());
        }
    }

    /** Inputs include their imports closures. The forgetting signature contains named class IRIs. */
    public static Result explain(OWLOntology background, OWLOntology observation, Set<IRI> forget)
            throws OWLOntologyCreationException {
        return run(background, observation, forget, true);
    }

    /** Research only. Return the pair after input checks but before witness cleanup and verification. */
    public static Result candidate(OWLOntology background, OWLOntology observation, Set<IRI> forget)
            throws OWLOntologyCreationException {
        return run(background, observation, forget, false);
    }

    private static Result run(OWLOntology background, OWLOntology observation, Set<IRI> forget, boolean verify)
            throws OWLOntologyCreationException {
        var kb = background.getLogicalAxioms(Imports.INCLUDED);
        var ob = observation.getLogicalAxioms(Imports.INCLUDED);
        var classes = Stream.concat(kb.stream(), ob.stream()).flatMap(OWLAxiom::classesInSignature)
                .filter(c -> !c.isBuiltIn()).map(OWLClass::getIRI).collect(Collectors.toSet());
        var pivots = new LinkedHashSet<AtomicConcept>();
        for (var iri : new TreeSet<>(forget)) {
            if (!classes.contains(iri))
                throw new IllegalArgumentException("Forgetting IRI is not a concept occurring in O or Phi: " + iri);
            pivots.add(OwlCodec.name(iri));
        }
        var manager = OWLManager.createOWLOntologyManager();
        var occupied = Stream.concat(background.signature(Imports.INCLUDED), observation.signature(Imports.INCLUDED))
                .map(OWLEntity::getIRI).collect(Collectors.toSet());
        var codec = new OwlCodec(manager.getOWLDataFactory(), occupied);
        var k = codec.read(kb);
        var o = codec.read(ob);
        var base = manager.createOntology(new HashSet<>(kb));
        var reasoners = new ReasonerFactory();
        var reasoner = reasoners.createReasoner(base);
        try {
            if (!reasoner.isConsistent()) return Result.withoutPair(Status.INCONSISTENT_BACKGROUND);
            if (reasoner.isEntailed(ob)) return Result.withoutPair(Status.ALREADY_ENTAILED);
        } finally {
            reasoner.dispose();
        }

        var joint = manager.createOntology(Stream.concat(kb.stream(), ob.stream()));
        reasoner = reasoners.createReasoner(joint);
        try {
            if (!reasoner.isConsistent()) return Result.withoutPair(Status.INCONSISTENT_OBSERVATION);
        } finally {
            reasoner.dispose();
        }

        // O ∪ Φ is consistent and Φ already has the requested signature.
        if (Collections.disjoint(Clauses.names(o), pivots))
            return new Result(verify ? Status.EXPLAINED : Status.UNVERIFIED, new LinkedHashSet<>(ob), Set.of());

        Calculus.Pair pair;
        try {
            pair = new Calculus().explain(k, o, pivots);
        } catch (CyclicCaseException e) {
            return Result.withoutPair(Status.CYCLIC);
        } catch (CloneNotSupportedException e) {
            throw new IllegalStateException("Could not copy a clause", e);
        }
        var h = codec.write(pair.hypothesis());
        var x = codec.write(pair.extension());
        if (!verify) return new Result(Status.UNVERIFIED, h, x);
        if (!x.isEmpty()) {
            // Test in O ∪ X. A constraint imposed by H must not make a witness appear vacuous.
            var anchored = manager.createOntology(Stream.concat(kb.stream(), x.stream()));
            var anchorReasoner = reasoners.createReasoner(anchored);
            var empty = new HashSet<AtomicConcept>();
            try {
                if (!anchorReasoner.isConsistent()) return Result.withoutPair(Status.INCONSISTENT_EXPLANATION);
                for (var name : Clauses.names(pair.extension())) {
                    if (!name.getText().startsWith("_u")) continue;
                    var cls = codec.write(name);
                    if (!occupied.contains(cls.getIRI()) && !anchorReasoner.isSatisfiable(cls)) empty.add(name);
                }
            } finally {
                anchorReasoner.dispose();
            }
            if (!empty.isEmpty()) {
                var clauses = new Clauses();
                try {
                    var cleanH = clauses.replaceWithBottom(pair.hypothesis(), empty, true);
                    var cleanX = clauses.replaceWithBottom(pair.extension(), empty, false);
                    h = codec.write(cleanH);
                    x = new LinkedHashSet<>(codec.write(Calculus.directAnchors(cleanH, cleanX)));
                } catch (CloneNotSupportedException e) {
                    throw new IllegalStateException("Could not simplify an empty witness", e);
                }
                // Substitution may leave a source constraint already entailed by O, e.g. C ⊑ ⊥.
                var backgroundReasoner = reasoners.createReasoner(base);
                try {
                    x.removeIf(backgroundReasoner::isEntailed);
                } finally {
                    backgroundReasoner.dispose();
                }
            }
        }
        if (h.stream().flatMap(OWLAxiom::classesInSignature).map(OWLClass::getIRI).anyMatch(forget::contains))
            return Result.withoutPair(Status.VERIFICATION_FAILED);
        base.addAxioms(h);
        base.addAxioms(x);
        reasoner = reasoners.createReasoner(base);
        try {
            if (!reasoner.isConsistent()) return Result.withoutPair(Status.INCONSISTENT_EXPLANATION);
            if (!reasoner.isEntailed(ob)) return Result.withoutPair(Status.VERIFICATION_FAILED);
            return new Result(Status.EXPLAINED, h, x);
        } finally {
            reasoner.dispose();
        }
    }
}
