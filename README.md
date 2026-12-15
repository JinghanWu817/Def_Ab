# Definitorial Abduction

**English** | [简体中文](README.zh-CN.md)

Given a background ontology **O** and an observation **Φ**, this tool asks what additional axioms would make Φ follow. You choose a set **F** of class names to exclude from the hypothesis. On success, the tool writes the hypothesis **H** and the associated extension **X** as two OWL files. Together with O, they explain Φ. The implementation is based on Algorithm 1 of the paper.

## Run with your own ontology

1. **Build the tool once.** From the directory containing `pom.xml`, run `mvn clean package` with JDK 17 or later and Maven. The first build downloads the dependencies and produces `target/definitorial-abduction-cli.jar`.
2. **Prepare two OWL files.** Put the axioms you take as given in `background.owl`. Put the axiom or axioms you want to explain in `observation.owl`. Use the same full IRI in both files wherever you mean the same class or property. The tool reads the imports closure of each file. If the background already entails every observation axiom, the tool reports `ALREADY_ENTAILED`.
3. **Choose the classes to forget.** For each named class you want to exclude from H, supply its full IRI with a separate `--forget` option. For example, if the prefix `ex:` expands to `https://example.org/vocab#`, pass `'https://example.org/vocab#B'` for `ex:B`. Each class must occur in a logical axiom of O or Φ. Omitting all `--forget` options sets F to the empty set.
4. **Run the command below.** Replace the two input paths and class IRI with your own. Choose a new output directory for each run. The tool creates it after verifying the explanation.

```sh
java -jar target/definitorial-abduction-cli.jar \
  --kb path/to/background.owl \
  --observation path/to/observation.owl \
  --forget 'https://example.org/vocab#B' \
  --out results/my-first-run
```

**Input scope.** The procedure targets acyclic ALCI TBoxes. It accepts subclass axioms with Boolean class expressions, existential and universal restrictions, and named object properties or their inverses. It also translates class equivalence, disjointness, and object-property domains and ranges into subclass axioms. Cycles of subclass axioms between named classes establish equivalence. For example, given `A ⊑ B` and `B ⊑ A`, forgetting `B` from the observation `D ⊑ B` gives `H = {D ⊑ A}` and `X = ∅`. The tool prefers a retained equivalent name. If all equivalent names are in the forgetting signature, it eliminates their representative when needed. Other cycles can also yield an explanation. As described in Appendix G, the tool checks each current background clause while eliminating a concept, including clauses produced by earlier eliminations. It verifies the resulting explanation against the full background. Individual assertions, role hierarchies and cardinality restrictions are outside this fragment.

**Clausal normalization.** When Φ already omits F, the tool can return H = Φ and X = ∅ after the input checks. During elimination it factors shared conjuncts before CNF distribution and can keep independent Boolean branches compact in H. Background clauses that require full distribution can still grow exponentially.

## Read H and X together

### Subclass chain (X = ∅)

The [background](examples/subclass-chain/background.owl) says `A ⊑ B`, and the [observation](examples/subclass-chain/observation.owl) says `D ⊑ B`. Run this command from the directory containing `pom.xml` to exclude B from H.

```sh
java -jar target/definitorial-abduction-cli.jar \
  --kb examples/subclass-chain/background.owl \
  --observation examples/subclass-chain/observation.owl \
  --forget 'https://example.org/vocab#B' \
  --out results/subclass-chain
```

The expected files are [hypothesis.owl](examples/subclass-chain/expected/hypothesis.owl) and [extension.owl](examples/subclass-chain/expected/extension.owl). Compare the logical axioms when checking your results, since the generated ontology IRI in the header can vary between runs.

Under `results/subclass-chain/`, `hypothesis.owl` contains **D ⊑ A**. Combining it with the background gives D ⊑ A ⊑ B, which entails the observation. The explanation uses only existing classes, so `extension.owl` contains zero logical axioms.

### Paper Example 1 (X ≠ ∅)

In this example the hypothesis uses a fresh class U. Run the command below and compare the two `extension.owl` files to see which axioms give U its meaning.

```sh
java -jar target/definitorial-abduction-cli.jar \
  --kb examples/influenza/background.owl \
  --observation examples/influenza/observation.owl \
  --forget 'urn:example:influenza#Influenza' \
  --out results/influenza
```

The expected files are [hypothesis.owl](examples/influenza/expected/hypothesis.owl) and [extension.owl](examples/influenza/expected/extension.owl).

The expected summary is `EXPLAINED  H = 1 axioms, X = 3 axioms`. Open the two files under `results/influenza/` in Protégé or a text editor. They use OWL Functional Syntax. Below, **U** stands for the same generated class IRI in both files.

| File | Axiom in the paper’s notation | How to read it |
| --- | --- | --- |
| `hypothesis.owl` (H) | DeadYoungAdults ⊑ ∀diagWith.U | Every diagWith successor of a DeadYoungAdults instance belongs to U. |
| `extension.owl` (X) | U ⊑ Influenza | Every U is an Influenza. This is the link needed to derive the observation from H. |
| `extension.owl` (X) | ReturnSoldiers ⊑ ∃diagWith.U | Every ReturnSoldiers instance has at least one diagWith successor in U. |
| `extension.owl` (X) | U ⊑ ∃diagWith⁻.ReturnSoldiers | Every U is a diagWith successor of some ReturnSoldiers instance. |

Start with H, then look up each fresh class in X by its IRI. Here H constrains the successors to U, and the first axiom of X places U inside Influenza. It follows that **DeadYoungAdults ⊑ ∀diagWith.Influenza**, the requested observation. The other two axioms anchor U to returning soldiers through the diagnosis relation. Seeing `Influenza` in X is expected because the forgetting restriction applies to H.

To check a result independently, create a working ontology that imports **O, H and X**, check its consistency, and query each axiom of **Φ** for entailment. Keep Φ separate as the query. The CLI performs these consistency and entailment checks with HermiT before exporting the two files.

## When a run produces no files

| CLI status | Meaning |
| --- | --- |
| `ALREADY_ENTAILED` | O already entails Φ. Check whether the observation also occurs in a background import. |
| `INCONSISTENT_BACKGROUND` | O itself is inconsistent. |
| `INCONSISTENT_OBSERVATION` | O and Φ are inconsistent when taken together. |
| `CYCLIC` | The current pivot occurs with both polarities in one background clause during reduction, or the elimination encounters a repeated pivot. This status describes the attempted run. |
| `INCONSISTENT_EXPLANATION` | O, H and X are jointly inconsistent. Another explanation may exist. |
| `VERIFICATION_FAILED` | The candidate failed the forgetting-signature or entailment check. |

For an explanation run, exit code 0 indicates a verified pair, 1 indicates one of the reasoning outcomes above, and 2 indicates an input or execution error. For an unrecognized forgetting IRI, check the namespace and spelling against the OWL file. For an existing output directory, choose a new path with `--out`.

## Use the Java API

Run `mvn install` to install the library locally, then add `org.definitorial:definitorial-abduction:1.0-SNAPSHOT` as a Maven dependency. With O and Φ loaded as OWL API `OWLOntology` objects, the same operation is available through the [Java entry point](src/main/java/org/definitorial/abduction/DefinitorialAbduction.java).

```java
var result = DefinitorialAbduction.explain(background, observation,
        Set.of(IRI.create("https://example.org/vocab#B")));
if (result.status() == DefinitorialAbduction.Status.EXPLAINED) {
    Set<OWLAxiom> hypothesis = result.hypothesis();
    Set<OWLAxiom> extension = result.extension();
}
```

To inspect the raw pair after input checks, call `DefinitorialAbduction.candidate(...)` with the same arguments. A generated pair has status `UNVERIFIED` and precedes empty-witness cleanup and final verification. The CLI continues to use `explain(...)`.

## From the paper to the code

| Paper step | Implementation |
| --- | --- |
| Normalization | [Clauses](src/main/java/org/definitorial/abduction/Clauses.java) uses the [simplifier](src/main/java/org/definitorial/abduction/SimplifierALCOI.java) for NNF, CNF and clause simplification. |
| Pivot reduction and the runtime cycle check (Appendix G) | [DefinerReduction](src/main/java/org/definitorial/abduction/DefinerReduction.java) introduces abbreviations and checks the polarity of the current pivot in each background clause. |
| Surfacing rules (Figure 1) | [Surfacing](src/main/java/org/definitorial/abduction/Surfacing.java) applies the ALCI rules for universal restrictions and existential witnesses. |
| Elimination and construction of H and X (Algorithm 1) | [Calculus](src/main/java/org/definitorial/abduction/Calculus.java) collects bounds, substitutes them by polarity, projects the background and retains the required witness axioms. |
