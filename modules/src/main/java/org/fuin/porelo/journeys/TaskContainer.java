package org.fuin.porelo.journeys;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.fuin.provewalk.surface.cli.Command;
import org.fuin.provewalk.surface.cli.CommandFailedException;
import org.fuin.provewalk.surface.cli.CommandLine;
import org.fuin.provewalk.surface.cli.CommandResult;

/** Looks into the container of a task without changing it. */
public final class TaskContainer {

    /**
     * Result of a test class.
     *
     * @param tests How many tests ran.
     * @param failed How many of them did not pass.
     */
    record Tests(int tests, int failed) {
    }

    private static final Pattern JAVA_VERSION = Pattern.compile("version \"([0-9]+)");

    private static final Pattern SUITE = Pattern.compile("<testsuite\\s[^>]*>");

    private final CommandLine commandLine = CommandLine.unrecorded();

    private final Workstation workstation;

    TaskContainer(Workstation workstation) {
        this.workstation = workstation;
    }

    /** Major version of the installed Java, or empty without one. */
    Optional<String> java(String task) throws IOException, InterruptedException, CommandFailedException {
        // Java prints its version to standard error.
        final Matcher version = JAVA_VERSION.matcher(run(task, "java", "-version").err());
        return version.find() ? Optional.of(version.group(1)) : Optional.empty();
    }

    /** What Maven reported when the agent last ran a test class, or empty if it never did. */
    Optional<Tests> tests(String task, String testClass)
            throws IOException, InterruptedException, CommandFailedException {
        final Matcher suite = SUITE.matcher(
                run(task, "cat", "/workspace/target/surefire-reports/TEST-" + testClass + ".xml").out());
        return suite.find()
                ? Optional.of(new Tests(number(suite.group(), "tests"),
                        number(suite.group(), "failures") + number(suite.group(), "errors")))
                : Optional.empty();
    }

    private static int number(String suite, String attribute) throws IOException {
        final Matcher value = Pattern.compile("\\s" + attribute + "=\"([0-9]+)\"").matcher(suite);
        if (!value.find()) {
            throw new IOException("The test report has no attribute \"" + attribute + "\"");
        }
        return Integer.parseInt(value.group(1));
    }

    private CommandResult run(String task, String... words)
            throws IOException, InterruptedException, CommandFailedException {
        final List<String> all = new ArrayList<>(
                List.of(workstation.podman(), "exec", workstation.container(task)));
        all.addAll(List.of(words));
        return commandLine.run(Command.of(all.toArray(String[]::new)));
    }
}
