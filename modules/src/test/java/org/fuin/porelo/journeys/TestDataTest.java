package org.fuin.porelo.journeys;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import javax.tools.ToolProvider;
import org.fuin.provewalk.surface.cli.Command;
import org.fuin.provewalk.surface.cli.CommandLine;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.platform.engine.discovery.DiscoverySelectors;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;
import org.junit.platform.launcher.listeners.SummaryGeneratingListener;

/** The unchanged example is built by Maven as a module of its own. This proves the changed version. */
class TestDataTest {

    @TempDir
    private Path directory;

    @Test
    void containsEveryFileOfTheExample() throws Exception {
        TestData.copyRepository("greeting", directory);

        assertThat(files(directory)).isEqualTo(files(Path.of("../examples/greeting")));
    }

    @Test
    void changedExampleCompilesAndPassesItsTests() throws Exception {
        TestData.copyRepository("greeting", directory);
        final String patch = TestData.change("greet-by-name");
        CommandLine.unrecorded().run(Command.of("git", "apply", "-").in(directory).reading(patch)).orThrow();

        assertThat(TestData.changedFiles(patch)).containsExactly(
                "src/main/java/com/example/Greeting.java", "src/test/java/com/example/GreetingTest.java");
        final Path classes = Files.createDirectory(directory.resolve("classes"));
        final int compiled = ToolProvider.getSystemJavaCompiler().run(null, null, null,
                "-proc:none", "-d", classes.toString(), "-cp", System.getProperty("java.class.path"),
                directory.resolve("src/main/java/com/example/Greeting.java").toString(),
                directory.resolve("src/test/java/com/example/GreetingTest.java").toString());
        assertThat(compiled).isZero();

        final SummaryGeneratingListener summary = new SummaryGeneratingListener();
        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {classes.toUri().toURL()},
                getClass().getClassLoader())) {
            LauncherFactory.create().execute(LauncherDiscoveryRequestBuilder.request()
                    .selectors(DiscoverySelectors.selectClass(loader.loadClass("com.example.GreetingTest")))
                    .build(), summary);
        }
        assertThat(summary.getSummary().getTestsFailedCount()).isZero();
        assertThat(summary.getSummary().getTestsSucceededCount()).isEqualTo(1);
    }

    private static List<String> files(Path root) throws Exception {
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(Files::isRegularFile).map(file -> root.relativize(file).toString())
                    .filter(file -> !file.startsWith("target")).sorted().toList();
        }
    }
}
