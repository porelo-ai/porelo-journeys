package org.fuin.porelo.journeys;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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

    /** Where the agent lives. */
    static final String HOME = "/home/agent";

    /** Exit code of a container in which a program does not exist. */
    private static final int NOT_FOUND = 127;

    private static final ObjectMapper JSON = new ObjectMapper();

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
        final CommandResult result = run(task, "java", "-version");
        if (result.exitCode() == NOT_FOUND) {
            return Optional.empty();
        }
        final Matcher version = JAVA_VERSION.matcher(result.orThrow().err());
        return version.find() ? Optional.of(version.group(1)) : Optional.empty();
    }

    /** What Maven reported when the agent last ran a test class, or empty if it never did. */
    Optional<Tests> tests(String task, String testClass)
            throws IOException, InterruptedException, CommandFailedException {
        final String report = "/workspace/target/surefire-reports/TEST-" + testClass + ".xml";
        if (!has(task, report)) {
            return Optional.empty();
        }
        final Matcher suite = SUITE.matcher(run(task, "cat", report).orThrow().out());
        return suite.find()
                ? Optional.of(new Tests(number(suite.group(), "tests"),
                        number(suite.group(), "failures") + number(suite.group(), "errors")))
                : Optional.empty();
    }

    /** Whether the agent sees a file. */
    boolean has(String task, String file) throws IOException, InterruptedException, CommandFailedException {
        final CommandResult result = run(task, "test", "-e", file);
        if (result.exitCode() > 1) {
            result.orThrow();
        }
        return result.exitCode() == 0;
    }

    /**
     * What Claude Code itself keeps of a conversation: requests, answers, and everything it read. One JSON per line,
     * and nothing before the first request.
     */
    String transcript(String task) throws IOException, InterruptedException, CommandFailedException {
        return run(task, "sh", "-c",
                "set -- " + HOME + "/.claude/projects/*/*.jsonl; [ ! -e \"$1\" ] || cat \"$@\"").orThrow().out();
    }

    /** The agent's last words on a request, or empty as long as it is still working on it. */
    Optional<String> answer(String task, String request)
            throws IOException, InterruptedException, CommandFailedException {
        boolean asked = false;
        for (final String line : transcript(task).lines().toList()) {
            final JsonNode entry;
            try {
                entry = JSON.readTree(line);
            } catch (JsonProcessingException ex) {
                // The agent is just writing this line.
                return Optional.empty();
            }
            final JsonNode message = entry.path("message");
            if (entry.path("type").asText().equals("user") && message.path("content").asText().equals(request)) {
                asked = true;
            } else if (asked && message.path("stop_reason").asText().equals("end_turn")) {
                for (final JsonNode part : message.path("content")) {
                    if (part.path("type").asText().equals("text")) {
                        return Optional.of(part.path("text").asText());
                    }
                }
            }
        }
        return Optional.empty();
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
                List.of(workstation.podman(), "exec", "--user", "agent", workstation.container(task)));
        all.addAll(List.of(words));
        return commandLine.run(Command.of(all.toArray(String[]::new)));
    }
}
