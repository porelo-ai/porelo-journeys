package org.fuin.porelo.journeys;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.fuin.provewalk.core.Checkpoint;
import org.fuin.provewalk.core.RunFiles;
import org.fuin.provewalk.core.RunStatus;

/** Compares two runs of a journey with the simulated model: what its agents asked, and the files that they handed in. */
final class SameCourse {

    private static final List<String> COMPARED = List.of(Results.MODEL_REQUESTS, Results.MODEL_OUTCOMES);

    private SameCourse() {
    }

    /** Compares the runs in the two folders, as {@link #compare} describes. */
    public static void main(String[] arguments) throws IOException {
        System.exit(compare(Path.of(arguments[0]), Path.of(arguments[1]),
                new PrintStream(System.out, true, StandardCharsets.UTF_8)));
    }

    /**
     * Writes the first difference of each kind.
     *
     * @return The exit code: 1 if the runs differ, or if one of them does not show its course.
     */
    static int compare(Path first, Path second, PrintStream out) throws IOException {
        final List<String> differences = differences(new RunFiles(first).readCheckpoint(), new RunFiles(second).readCheckpoint());
        if (differences.isEmpty()) {
            out.println("Both runs took the same course");
            return 0;
        }
        differences.forEach(out::println);
        return 1;
    }

    private static List<String> differences(Checkpoint first, Checkpoint second) {
        final List<String> differences = new ArrayList<>();
        if (!first.journey().equals(second.journey()) || first.run().equals(second.run())) {
            differences.add("These are not two runs of one journey");
        }
        for (final Checkpoint run : List.of(first, second)) {
            if (run.status() != RunStatus.PASSED) {
                differences.add(run.run() + " has not passed");
            }
        }
        for (final String name : COMPARED) {
            final Optional<String> one = saved(first, name);
            final Optional<String> other = saved(second, name);
            if (one.isEmpty() || other.isEmpty()) {
                differences.add(name + " is missing in " + (one.isEmpty() ? first : second).run());
            } else if (!one.get().equals(other.get())) {
                differences.add(name + " differs: " + firstDifference(one.get().lines().toList(), other.get().lines().toList()));
            }
        }
        return differences;
    }

    private static Optional<String> saved(Checkpoint run, String name) {
        return run.completed().stream().map(each -> each.results().get(name))
                .filter(value -> value != null && !value.isBlank()).findFirst();
    }

    private static String firstDifference(List<String> one, List<String> other) {
        int line = 0;
        while (line < one.size() && line < other.size() && one.get(line).equals(other.get(line))) {
            line++;
        }
        return "line " + (line + 1) + " is \"" + lineOf(one, line) + "\" and \"" + lineOf(other, line) + "\"";
    }

    private static String lineOf(List<String> lines, int number) {
        return number < lines.size() ? lines.get(number) : "";
    }
}
