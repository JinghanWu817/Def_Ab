package org.definitorial.abduction;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.semanticweb.HermiT.ReasonerFactory;
import org.semanticweb.owlapi.apibinding.OWLManager;
import org.semanticweb.owlapi.io.StringDocumentSource;
import org.semanticweb.owlapi.model.*;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Collectors;
import static org.definitorial.abduction.DefinitorialAbduction.Status.*;
import static org.junit.jupiter.api.Assertions.*;

class AbductionTest {
    private static final String NS = "urn:test#";
    private final OWLDataFactory data = OWLManager.getOWLDataFactory();

    private OWLOntology ontology(String axioms) throws Exception {
        return OWLManager.createOWLOntologyManager().loadOntologyFromOntologyDocument(
                new StringDocumentSource("Prefix(:=<" + NS + ">) Ontology(" + axioms + ")"));
    }

    private DefinitorialAbduction.Result explain(String background, String observation, String... names) throws Exception {
        var forget = new HashSet<IRI>();
        for (String name : names) forget.add(IRI.create(NS + name));
        return DefinitorialAbduction.explain(ontology(background), ontology(observation), forget);
    }

    private Set<OWLAxiom> logicalAxioms(OWLOntology ontology) {
        return ontology.logicalAxioms()
                .<OWLAxiom>map(axiom -> axiom.getAxiomWithoutAnnotations())
                .collect(Collectors.toSet());
    }

    private void assertMatchesExpected(Path expectedFile, OWLOntology actual) throws OWLOntologyCreationException {
        var expected = OWLManager.createOWLOntologyManager().loadOntologyFromOntologyDocument(expectedFile.toFile());
        assertEquals(logicalAxioms(expected), logicalAxioms(actual), expectedFile.toString());
    }

    @ParameterizedTest(name = "{0} matches the expected H and X")
    @CsvSource({
            "subclass-chain, https://example.org/vocab#B",
            "influenza, urn:example:influenza#Influenza"
    })
    void exampleSurvivesOwlRoundTrip(String example, String forgetIri, @TempDir Path temp) throws Exception {
        var exampleDir = Path.of("examples", example);
        var kbPath = exampleDir.resolve("background.owl");
        var obPath = exampleDir.resolve("observation.owl");
        var output = temp.resolve("result");
        String[] args = {"--kb", kbPath.toString(), "--observation", obPath.toString(),
                "--forget", forgetIri, "--out", output.toString()};
        assertEquals(0, Main.run(args));
        assertThrows(IllegalArgumentException.class, () -> Main.run(args));

        var manager = OWLManager.createOWLOntologyManager();
        var kb = manager.loadOntologyFromOntologyDocument(kbPath.toFile());
        var ob = manager.loadOntologyFromOntologyDocument(obPath.toFile());
        var h = manager.loadOntologyFromOntologyDocument(output.resolve("hypothesis.owl").toFile());
        var x = manager.loadOntologyFromOntologyDocument(output.resolve("extension.owl").toFile());
        var expected = exampleDir.resolve("expected");
        assertAll(
                () -> assertMatchesExpected(expected.resolve("hypothesis.owl"), h),
                () -> assertMatchesExpected(expected.resolve("extension.owl"), x));

        kb.addAxioms(h.axioms());
        kb.addAxioms(x.axioms());
        var reasoner = new ReasonerFactory().createReasoner(kb);
        try {
            assertTrue(reasoner.isConsistent());
            assertTrue(reasoner.isEntailed(ob.getLogicalAxioms()));
        } finally {
            reasoner.dispose();
        }
    }

    @Test void chainsEliminateMultiplePivots() throws Exception {
        var r = explain("SubClassOf(:A :B) SubClassOf(:B :C)", "SubClassOf(:D :C)", "B", "C");
        assertEquals(EXPLAINED, r.status());
        assertEquals(ontology("SubClassOf(:D :A)").getLogicalAxioms(), r.hypothesis());
        assertTrue(r.extension().isEmpty());
    }

    @Test void acceptsEmptySignature() throws Exception {
        var r = explain("", "SubClassOf(:A :B)");
        assertEquals(EXPLAINED, r.status());
        assertEquals(ontology("SubClassOf(:A :B)").getLogicalAxioms(), r.hypothesis());
        assertTrue(r.extension().isEmpty());
    }

    @Test void avoidsTheWideCartesianProductWithAndWithoutAPivot() throws Exception {
        var names = java.util.stream.IntStream.range(0, 31).mapToObj(i -> ":B" + i).toList();
        var terms = names.stream().map(b -> "ObjectIntersectionOf(:A " + b + ")").toList();
        String ob = "SubClassOf(:D ObjectUnionOf(" + String.join(" ", terms) + "))";
        var direct = explain("", ob);
        assertEquals(EXPLAINED, direct.status());
        assertEquals(ontology(ob).getLogicalAxioms(), direct.hypothesis());
        assertTrue(direct.extension().isEmpty());

        var wideBackground = explain(ob, "SubClassOf(:Z :A)", "A");
        assertEquals(EXPLAINED, wideBackground.status());
        assertEquals(ontology("SubClassOf(:Z :D)").getLogicalAxioms(), wideBackground.hypothesis());
        assertTrue(wideBackground.extension().isEmpty());

        var eliminated = explain("SubClassOf(:L :A)", ob, "A");
        var expected = ontology("SubClassOf(:D :L) SubClassOf(:D ObjectUnionOf(" + String.join(" ", names) + "))");
        assertEquals(EXPLAINED, eliminated.status());
        assertEquals(expected.getLogicalAxioms(), eliminated.hypothesis());
        assertTrue(eliminated.extension().isEmpty());
    }

    @Test void keepsIndependentObservationBranchesCompactDuringElimination() throws Exception {
        var branches = java.util.stream.IntStream.range(0, 31)
                .mapToObj(i -> "ObjectIntersectionOf(:B" + i + " :C" + i + ")")
                .collect(Collectors.joining(" "));
        String ob = "SubClassOf(:A ObjectUnionOf(" + branches + "))";
        var result = explain("SubClassOf(:A :U)", ob, "A");
        assertEquals(EXPLAINED, result.status());
        assertEquals(ontology(ob.replace(":A ", ":U ")).getLogicalAxioms(), result.hypothesis());
        assertTrue(result.extension().isEmpty());
    }

    @Test void usesAlgorithmOnePolarityBoundsForObservationOnlyConcepts() throws Exception {
        var result = explain("SubClassOf(owl:Thing ObjectSomeValuesFrom(:r owl:Thing))",
                "SubClassOf(ObjectSomeValuesFrom(:r :A) ObjectSomeValuesFrom(:r ObjectIntersectionOf(:A :B)))", "A");
        assertEquals(INCONSISTENT_EXPLANATION, result.status());
        assertTrue(result.hypothesis().isEmpty() && result.extension().isEmpty());
    }

    @Test void usesBothPolaritiesWithinOneObservation() throws Exception {
        var r = explain("SubClassOf(:L :A) SubClassOf(:A :U)",
                "SubClassOf(ObjectSomeValuesFrom(:r :A) ObjectAllValuesFrom(:s :A))", "A");
        assertEquals(EXPLAINED, r.status());
        assertEquals(1, r.hypothesis().size());
        assertEquals(Set.of("L","U"), r.hypothesis().iterator().next().classesInSignature()
                .filter(c -> !c.isBuiltIn()).map(c -> c.getIRI().getShortForm()).collect(java.util.stream.Collectors.toSet()));
    }

    @Test void purifiesObservationOnlyPivot() throws Exception {
        var r = explain("", "SubClassOf(:A :B)", "B");
        assertEquals(EXPLAINED, r.status());
        assertEquals(ontology("SubClassOf(:A owl:Nothing)").getLogicalAxioms(), r.hypothesis());
    }

    @Test void keepsTheDefinerSymbolWithoutAddingItsDefinition() throws Exception {
        var r = explain("Declaration(Class(<urn:definitorial-abduction:fresh:0#Definer_0>)) "
                        + "SubClassOf(:A ObjectSomeValuesFrom(ObjectInverseOf(:r) ObjectSomeValuesFrom(:s :P)))",
                        "SubClassOf(:D ObjectSomeValuesFrom(:s :P))", "P");
        assertEquals(EXPLAINED, r.status());
        String u = "<urn:definitorial-abduction:fresh:1#_u0>";
        String d = "<urn:definitorial-abduction:fresh:1#Definer_0>";
        assertEquals(logicalAxioms(ontology("SubClassOf(:D ObjectSomeValuesFrom(:s " + u + "))")), r.hypothesis());
        assertEquals(logicalAxioms(ontology("SubClassOf(" + d + " ObjectSomeValuesFrom(:s " + u + ")) "
                + "SubClassOf(" + u + " :P) SubClassOf(" + u + " ObjectSomeValuesFrom(ObjectInverseOf(:s) " + d + "))")),
                r.extension());
    }

    @Test void keepsOnlyClausesMentioningAWitnessInTheHypothesis() throws Exception {
        var kb = "SubClassOf(:L ObjectSomeValuesFrom(:r :A)) SubClassOf(:A ObjectSomeValuesFrom(:s :B))";
        var result = explain(kb, "SubClassOf(:T :A) SubClassOf(:B :K)", "A", "B");
        assertEquals(EXPLAINED, result.status());
        // The second source and backward clauses mention the first witness. Its content clause does not.
        assertEquals(5, result.extension().size());
        assertFalse(result.extension().stream().flatMap(OWLAxiom::classesInSignature)
                .anyMatch(c -> c.getIRI().equals(IRI.create(NS + "B"))));
    }

    @Test void unverifiedCandidateCanFailEvenWithOnePositivePivot() throws Exception {
        var o = ontology("SubClassOf(:S ObjectSomeValuesFrom(:r ObjectAllValuesFrom(:s :A)))");
        var phi = ontology("SubClassOf(:T :A)");
        var f = Set.of(IRI.create(NS + "A"));
        var raw = DefinitorialAbduction.candidate(o, phi, f);
        assertEquals(UNVERIFIED, raw.status());
        String u = "<urn:definitorial-abduction:fresh:0#_u0>";
        String d = "<urn:definitorial-abduction:fresh:0#Definer_0>";
        assertEquals(logicalAxioms(ontology("SubClassOf(:T ObjectSomeValuesFrom(ObjectInverseOf(:s) " + u + "))")),
                raw.hypothesis());
        assertEquals(logicalAxioms(ontology("SubClassOf(:S ObjectSomeValuesFrom(:r " + u + ")) "
                + "SubClassOf(" + u + " " + d + ") SubClassOf(" + u + " ObjectSomeValuesFrom(ObjectInverseOf(:r) :S))")),
                raw.extension());
        var axioms = logicalAxioms(o);
        axioms.addAll(raw.extension());
        axioms.addAll(raw.hypothesis());
        var reasoner = new ReasonerFactory().createReasoner(OWLManager.createOWLOntologyManager().createOntology(axioms));
        try {
            assertTrue(reasoner.isConsistent());
            assertFalse(reasoner.isEntailed(logicalAxioms(phi)));
        } finally {
            reasoner.dispose();
        }
    }

    @Test void verificationFailureDoesNotExcludeAnotherExplanationAtFixedX() throws Exception {
        var o = ontology("SubClassOf(:S ObjectSomeValuesFrom(:r ObjectAllValuesFrom(:s :A))) SubClassOf(:L :A)");
        var phi = ontology("SubClassOf(:T :A)");
        var f = Set.of(IRI.create(NS + "A"));
        var raw = DefinitorialAbduction.candidate(o, phi, f);
        assertEquals(UNVERIFIED, raw.status());
        assertEquals(3, raw.extension().size());
        assertEquals(VERIFICATION_FAILED, DefinitorialAbduction.explain(o, phi, f).status());
        var axioms = logicalAxioms(o);
        axioms.addAll(raw.extension());
        axioms.addAll(logicalAxioms(ontology("SubClassOf(:T :L)")));
        var reasoner = new ReasonerFactory().createReasoner(OWLManager.createOWLOntologyManager().createOntology(axioms));
        try {
            assertTrue(reasoner.isConsistent());
            assertTrue(reasoner.isSatisfiable(data.getOWLClass(IRI.create(NS + "T"))));
            assertTrue(reasoner.isEntailed(logicalAxioms(phi)));
        } finally {
            reasoner.dispose();
        }
    }

    @Test void verifiedCandidateNeedNotBeOptimalAtFixedX() throws Exception {
        var o = ontology("SubClassOf(:S ObjectSomeValuesFrom(:r ObjectSomeValuesFrom(:s :A))) SubClassOf(:A :B)");
        var phi = ontology("SubClassOf(:T ObjectSomeValuesFrom(:r ObjectSomeValuesFrom(:s :A)))");
        var pair = DefinitorialAbduction.explain(o, phi, Set.of(IRI.create(NS + "A")));
        assertEquals(EXPLAINED, pair.status());
        var axioms = logicalAxioms(o);
        axioms.addAll(pair.extension());
        // The disjunction weakens the returned hypothesis while still explaining the observation.
        String u = "<urn:definitorial-abduction:fresh:0#_u0>";
        String path = "ObjectSomeValuesFrom(:r ObjectSomeValuesFrom(:s " + u + "))";
        assertEquals(logicalAxioms(ontology("SubClassOf(:T " + path + ")")), pair.hypothesis());
        axioms.addAll(logicalAxioms(ontology("SubClassOf(:T ObjectUnionOf(:S " + path + "))")));
        var reasoner = new ReasonerFactory().createReasoner(OWLManager.createOWLOntologyManager().createOntology(axioms));
        try {
            assertTrue(reasoner.isConsistent());
            assertTrue(reasoner.isEntailed(logicalAxioms(phi)));
            assertFalse(reasoner.isEntailed(pair.hypothesis()));
        } finally {
            reasoner.dispose();
        }
    }

    @Test void deletingTheOnlyWitnessDoesNotExportAnOrphanDefinerConstraint() throws Exception {
        var kb = "SubClassOf(:S ObjectSomeValuesFrom(:r ObjectSomeValuesFrom(:s :A))) "
                + "SubClassOf(:A :Q) SubClassOf(:A ObjectComplementOf(:Q))";
        var result = explain(kb, "SubClassOf(:T :A)", "A");
        assertEquals(EXPLAINED, result.status());
        assertEquals(logicalAxioms(ontology("SubClassOf(:T owl:Nothing)")), result.hypothesis());
        assertTrue(result.extension().isEmpty(), result.extension().toString());
    }

    @Test void missingDefinerLinkFailsFinalEntailment() throws Exception {
        var result = explain("SubClassOf(:S ObjectSomeValuesFrom(:r ObjectAllValuesFrom(:s :A)))",
                "SubClassOf(:T :A)", "A");
        assertEquals(VERIFICATION_FAILED, result.status());
        assertTrue(result.hypothesis().isEmpty() && result.extension().isEmpty());
    }

    @Test void preservesInverseInputRoles() throws Exception {
        var r = explain("SubClassOf(:A ObjectSomeValuesFrom(ObjectInverseOf(:r) :P))", "SubClassOf(:D :P)", "P");
        var d = data.getOWLObjectProperty(IRI.create(NS + "r"));
        assertTrue(r.extension().stream().flatMap(OWLAxiom::nestedClassExpressions)
                .filter(OWLObjectSomeValuesFrom.class::isInstance).map(OWLObjectSomeValuesFrom.class::cast)
                .anyMatch(e -> e.getProperty().equals(d)));
    }

    @Test void distinguishesSameShortNameAndProtectsOccupiedWitnessIri() throws Exception {
        var r = explain("SubClassOf(<urn:other#P> :P)", "SubClassOf(:A :P)", "P");
        assertEquals(ontology("SubClassOf(:A <urn:other#P>)").getLogicalAxioms(), r.hypothesis());
        r = explain("Declaration(Class(<urn:definitorial-abduction:fresh:0#_u0>)) SubClassOf(:L ObjectSomeValuesFrom(:r :P))",
                "SubClassOf(:D :P)", "P");
        assertTrue(r.hypothesis().stream().flatMap(OWLAxiom::classesInSignature)
                .anyMatch(c -> c.getIRI().equals(IRI.create("urn:definitorial-abduction:fresh:1#_u0"))));
    }

    @Test void distinguishesLogicalOutcomes() throws Exception {
        assertEquals(ALREADY_ENTAILED, explain("SubClassOf(:A :B)", "SubClassOf(:A :B)").status());
        assertEquals(INCONSISTENT_BACKGROUND, explain("SubClassOf(owl:Thing owl:Nothing)", "").status());
        assertEquals(INCONSISTENT_OBSERVATION, explain("SubClassOf(owl:Thing :A)", "SubClassOf(:A owl:Nothing)").status());
        assertEquals(INCONSISTENT_EXPLANATION, explain("", "SubClassOf(owl:Thing :A)", "A").status());
        assertEquals(CYCLIC, explain("SubClassOf(:B ObjectSomeValuesFrom(:r :B))", "SubClassOf(:C :B)", "B").status());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "SubClassOf(:P :L)", "SubClassOf(:A :P)"})
    void explainsWithACycleOutsideTheEliminatedConcept(String link) throws Exception {
        var kb = "SubClassOf(:P :Q) SubClassOf(:Q :P) SubClassOf(:L :A) " + link;
        var result = explain(kb, "SubClassOf(:D :A)", "A", "Q");
        assertEquals(EXPLAINED, result.status());
        assertEquals(ontology("SubClassOf(:D :L)").getLogicalAxioms(), result.hypothesis());
        assertTrue(result.extension().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "SubClassOf(:A :B) SubClassOf(:B :A)",
            "EquivalentClasses(:A :B)",
            "SubClassOf(:A :P) SubClassOf(:P :B) SubClassOf(:B :A)"
    })
    void usesRetainedEquivalentName(String kb) throws Exception {
        var result = explain(kb, "SubClassOf(:D :B)", "B");
        assertEquals(EXPLAINED, result.status());
        assertEquals(ontology("SubClassOf(:D :A)").getLogicalAxioms(), result.hypothesis());
        assertTrue(result.extension().isEmpty());
    }

    @Test void replacesEquivalentNamesUnderRestrictionsInBothPolarities() throws Exception {
        var result = explain("EquivalentClasses(:A :B)",
                "SubClassOf(ObjectSomeValuesFrom(:r :B) ObjectAllValuesFrom(:s :B))", "B");
        assertEquals(EXPLAINED, result.status());
        var expected = ontology("SubClassOf(ObjectSomeValuesFrom(:r :A) ObjectAllValuesFrom(:s :A))");
        var actual = OWLManager.createOWLOntologyManager().createOntology(result.hypothesis());
        var factory = new ReasonerFactory();
        var fromExpected = factory.createReasoner(expected);
        var fromActual = factory.createReasoner(actual);
        try {
            assertTrue(fromExpected.isEntailed(result.hypothesis()));
            assertTrue(fromActual.isEntailed(expected.getLogicalAxioms()));
        } finally {
            fromExpected.dispose();
            fromActual.dispose();
        }
        assertTrue(result.extension().isEmpty());
    }

    @Test void eliminatesWholeForgottenEquivalenceClassUsingAnExternalBound() throws Exception {
        var result = explain("SubClassOf(:L :B) EquivalentClasses(:A :B)", "SubClassOf(:D :A)", "A", "B");
        assertEquals(EXPLAINED, result.status());
        assertEquals(ontology("SubClassOf(:D :L)").getLogicalAxioms(), result.hypothesis());
        assertTrue(result.extension().isEmpty());
    }

    @Test void explainsWhenARoleDependencyReturnsToThePivotThroughAnotherClause() throws Exception {
        var kb = "SubClassOf(:A ObjectSomeValuesFrom(:r :B)) SubClassOf(:B :A)";
        var result = explain(kb, "SubClassOf(:D :A)", "A");
        assertEquals(EXPLAINED, result.status());
        assertEquals(ontology("SubClassOf(:D :B)").getLogicalAxioms(), result.hypothesis());
        assertTrue(result.extension().isEmpty());
    }

    @Test void surfacesAWitnessForALaterPivotInACycle() throws Exception {
        var kb = "SubClassOf(:B :A) SubClassOf(:B :P) SubClassOf(:P ObjectSomeValuesFrom(:r :B))";
        var result = explain(kb, "SubClassOf(:D :A)", "A", "B");
        assertEquals(EXPLAINED, result.status());
        assertEquals(3, result.extension().size());
    }

    @Test void detectsMixedPolarityOfALaterPivotAfterProjection() throws Exception {
        // Eliminating A projects ∃r⁻.B ⊑ B into the background. The hypothesis still needs B.
        var kb = "SubClassOf(:A :B) SubClassOf(:B ObjectAllValuesFrom(:r :A))";
        assertEquals(CYCLIC, explain(kb, "SubClassOf(:D :A)", "A", "B").status());
    }

    @Test void validatesHypothesisAgainstTheWholeCyclicBackground() throws Exception {
        var kb = "SubClassOf(:P :Q) SubClassOf(:Q :P) SubClassOf(:Q :D) "
                + "SubClassOf(owl:Thing ObjectSomeValuesFrom(:s :P))";
        // Eliminating observation-only A yields D ⊑ ⊥, but the background forces D to be nonempty.
        assertEquals(INCONSISTENT_EXPLANATION, explain(kb, "SubClassOf(:D :A)", "A").status());
    }

    @Test void readsImportedLogicalAxioms() throws Exception {
        var manager = OWLManager.createOWLOntologyManager();
        var importedIri = IRI.create("urn:test:imported");
        manager.createOntology(new HashSet<>(ontology("SubClassOf(:A :B)").getLogicalAxioms()), importedIri);
        var kb = manager.createOntology();
        manager.applyChange(new AddImport(kb, data.getOWLImportsDeclaration(importedIri)));
        var r = DefinitorialAbduction.explain(kb, ontology("SubClassOf(:D :B)"), Set.of(IRI.create(NS + "B")));
        assertEquals(EXPLAINED, r.status());
        assertEquals(ontology("SubClassOf(:D :A)").getLogicalAxioms(), r.hypothesis());
    }

    @Test void surfacesAnUnconditionalExistentialWithAResidual() throws Exception {
        var r = explain("SubClassOf(owl:Thing ObjectSomeValuesFrom(:r ObjectUnionOf(:P :B)))",
                        "SubClassOf(:D :P)", "P");
        assertEquals(EXPLAINED, r.status());
        assertEquals(3, r.extension().size());
        assertTrue(r.extension().stream().flatMap(OWLAxiom::classesInSignature)
                .anyMatch(c -> c.getIRI().equals(IRI.create(NS + "P"))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"A", "C"})
    void removesWitnessWhenFillerOrSourceIsEmpty(String empty) throws Exception {
        var background = "SubClassOf(:" + empty + " :P) SubClassOf(:" + empty + " ObjectComplementOf(:P)) "
                + "SubClassOf(:C ObjectSomeValuesFrom(:r :A))";
        var result = explain(background, "SubClassOf(:D :A)", "A");
        assertEquals(EXPLAINED, result.status());
        assertEquals(ontology("SubClassOf(:D owl:Nothing)").getLogicalAxioms(), result.hypothesis());
        assertTrue(result.extension().isEmpty());
    }

    @Test void unsupportedInputsFailExplicitly() {
        assertThrows(IllegalArgumentException.class, () -> explain("", "ClassAssertion(:A :individual)"));
        assertThrows(IllegalArgumentException.class, () -> explain("", "SubClassOf(:A ObjectMinCardinality(2 :r :B))"));
        assertThrows(IllegalArgumentException.class, () -> explain("", "SubClassOf(:A :B)", "DoesNotExist"));
    }
}
