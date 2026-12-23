package org.fuin.porelo.journeys;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Example repositories and prepared changes. */
final class TestData {

    private static final List<String> GREETING = List.of(
            "pom.xml", "src/main/java/com/example/Greeting.java", "src/test/java/com/example/GreetingTest.java");

    private TestData() {
    }

    /** Writes the files of an example repository. */
    static void copyRepository(String name, Path target) throws IOException {
        if (!name.equals("greeting")) {
            throw new IllegalArgumentException("There is no example repository \"" + name + "\"");
        }
        for (final String file : GREETING) {
            final Path path = target.resolve(file);
            Files.createDirectories(path.resolve(".."));
            Files.writeString(path, resource("examples/" + name + "/" + file));
        }
    }

    /** Returns a prepared change as a Git patch. */
    static String change(String name) throws IOException {
        return resource("changes/" + name + ".patch");
    }

    /** The files a patch changes. */
    static Set<String> changedFiles(String patch) {
        final Set<String> files = new TreeSet<>();
        patch.lines().filter(line -> line.startsWith("diff --git a/"))
                .forEach(line -> files.add(line.substring(line.indexOf(" b/") + 3)));
        return files;
    }

    private static String resource(String name) throws IOException {
        try (InputStream in = TestData.class.getClassLoader().getResourceAsStream(name)) {
            if (in == null) {
                throw new IllegalArgumentException("There is no test data \"" + name + "\"");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
