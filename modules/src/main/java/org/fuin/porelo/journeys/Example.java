package org.fuin.porelo.journeys;

import java.util.List;
import java.util.Set;

/**
 * A public repository that plays the project a person already has. It is always used in the same state.
 *
 * @param name Name of the repository.
 * @param source Where it is cloned from.
 * @param commit The commit on {@code main} that the journey starts with.
 * @param parents Files in the person's local Maven repository that show that they have built the project before. Porelo
 *     reads the Java version from them.
 * @param java Java version the project needs.
 * @param hosts Hosts that a build of the project needs.
 * @param changed Files that every solution of the journey's request changes.
 * @param testClass Test that every solution of the journey's request extends.
 */
record Example(String name, String source, String commit, List<String> parents, String java, List<String> hosts,
        Set<String> changed, String testClass) {

    /** A small library with tests, built with Maven. */
    static final Example UTILS4J = new Example("utils4j", "https://github.com/fuinorg/utils4j.git",
            "8a2b2bcc4464978cdd693912c72a86c9d45a8d4f",
            List.of("org/fuin/pom/2.0.2/pom-2.0.2.pom", "org/fuin/bom/1.0.0/bom-1.0.0.pom"), "25",
            List.of("repo.maven.apache.org", "central.sonatype.com"),
            Set.of("src/main/java/org/fuin/utils4j/Utils4J.java", "src/test/java/org/fuin/utils4j/Utils4JTest.java"),
            "org.fuin.utils4j.Utils4JTest");

    /** The class that the journey's requests are about. */
    String mainClass() {
        return changed.stream().filter(file -> file.startsWith("src/main/")).findFirst().orElseThrow();
    }

    /** Files outside {@code src} in which an agent may describe its change. */
    static final Set<String> DESCRIPTIONS = Set.of("CHANGELOG.md", "README.md");
}
