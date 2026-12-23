package org.fuin.porelo.journeys;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The example itself is built by Maven as a module of its own. */
class TestDataTest {

    @TempDir
    private Path directory;

    @Test
    void containsEveryFileOfTheExample() throws Exception {
        TestData.copyRepository("greeting", directory);

        assertThat(files(directory)).isEqualTo(files(Path.of("../examples/greeting"))).containsAll(TestData.JAVA_FILES);
    }

    private static List<String> files(Path root) throws Exception {
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(Files::isRegularFile).map(file -> root.relativize(file).toString())
                    .filter(file -> !file.startsWith("target")).sorted().toList();
        }
    }
}
