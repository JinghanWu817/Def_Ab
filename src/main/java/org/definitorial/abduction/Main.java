package org.definitorial.abduction;

import java.nio.file.*;
import java.util.*;
import org.semanticweb.owlapi.apibinding.OWLManager;
import org.semanticweb.owlapi.formats.FunctionalSyntaxDocumentFormat;
import org.semanticweb.owlapi.model.*;

public final class Main {
    private static final String USAGE = """
            Usage: java -jar definitorial-abduction-cli.jar --kb O.owl --observation Phi.owl
                     --out NEW_DIRECTORY [--forget FULL_CLASS_IRI ...]
            Repeat --forget for each concept to eliminate. Omit it for the empty signature.
            A verified explanation is saved as hypothesis.owl and extension.owl.
            """;

    public static void main(String[] args) {
        try {
            System.exit(run(args));
        } catch (Exception e) {
            System.err.println("Error: " + e.getMessage());
            System.exit(2);
        }
    }

    static int run(String... args) throws Exception {
        if (Arrays.equals(args, new String[]{"--help"}) || Arrays.equals(args, new String[]{"-h"})) {
            System.out.print(USAGE);
            return 0;
        }
        Map<String, Path> paths = new HashMap<>();
        Set<IRI> forget = new LinkedHashSet<>();
        for (int i = 0; i < args.length; i++) {
            String option = args[i];
            if (!Set.of("--kb", "--observation", "--out", "--forget").contains(option))
                throw new IllegalArgumentException("Unknown option " + option + "\n" + USAGE);
            if (++i >= args.length || args[i].startsWith("--"))
                throw new IllegalArgumentException("Missing value for " + option);
            if (option.equals("--forget")) forget.add(IRI.create(args[i]));
            else if (paths.put(option, Path.of(args[i])) != null)
                throw new IllegalArgumentException("Duplicate option " + option);
        }
        if (paths.size() != 3) throw new IllegalArgumentException(USAGE);
        Path out = paths.get("--out").toAbsolutePath().normalize();
        if (Files.exists(out, LinkOption.NOFOLLOW_LINKS))
            throw new IllegalArgumentException("Output directory already exists: " + out);
        var kb = load(paths.get("--kb"));
        var ob = load(paths.get("--observation"));
        var result = DefinitorialAbduction.explain(kb, ob, forget);
        if (result.status() != DefinitorialAbduction.Status.EXPLAINED) {
            System.out.println(result.status());
            return 1;
        }
        Files.createDirectories(out.getParent());
        Path temp = Files.createTempDirectory(out.getParent(), ".abduction-");
        try {
            save(result.hypothesis(), temp.resolve("hypothesis.owl"));
            save(result.extension(), temp.resolve("extension.owl"));
            Files.move(temp, out);
        } finally {
            Files.deleteIfExists(temp.resolve("hypothesis.owl"));
            Files.deleteIfExists(temp.resolve("extension.owl"));
            Files.deleteIfExists(temp);
        }
        System.out.printf("EXPLAINED  H = %d axioms, X = %d axioms%n%s%n",
                result.hypothesis().size(), result.extension().size(), out);
        return 0;
    }

    private static OWLOntology load(Path path) throws OWLOntologyCreationException {
        return OWLManager.createOWLOntologyManager().loadOntologyFromOntologyDocument(path.toFile());
    }

    private static void save(Set<OWLAxiom> axioms, Path path) throws OWLOntologyCreationException, OWLOntologyStorageException {
        var manager = OWLManager.createOWLOntologyManager();
        var ontology = manager.createOntology(axioms);
        manager.saveOntology(ontology, new FunctionalSyntaxDocumentFormat(), IRI.create(path.toUri()));
    }
}
