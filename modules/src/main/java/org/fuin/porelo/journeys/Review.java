package org.fuin.porelo.journeys;

import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import org.fuin.provewalk.core.Context;

/**
 * What a person reviews.
 *
 * @param checkout Where the person works on the repository.
 * @param repository Name of the repository in {@code default}.
 * @param task Task that handed in the change.
 * @param commit The commit that waits.
 * @param file The changed file that matters most.
 * @param added Lines that the commit adds to that file.
 */
record Review(Path checkout, String repository, String task, String commit, String file, List<String> added) {

    /** Shorter lines, such as a single brace, occur in every file. */
    private static final int TELLING = 12;

    private static final Pattern SPACE = Pattern.compile("\\s+");

    /** The review of the commit that an earlier module has found at the gate. */
    static Review of(Context context, Workstation workstation, Example example, String commit) throws Exception {
        final String task = context.value("task");
        final String repository = context.result(Results.repository(task));
        final String file = mainFile(context, repository, example);
        return new Review(workstation.checkout(repository), repository, task, commit, file,
                context.reader(Git.class).addedLines(workstation.mirror(repository),
                        context.result(Results.initialCommit(repository)), commit, file));
    }

    /** The changed file that matters most. */
    static String mainFile(Context context, String repository, Example example) {
        return context.findResult(Results.mainFile(repository)).orElseGet(example::mainClass);
    }

    /** The branch that Porelo suggests for the change of a task. */
    static String branch(String task) {
        return "porelo/" + task;
    }

    /** Whether a text contains one of the added lines. An editor shows only some, and colors a line in pieces. */
    boolean isIn(String text) {
        final String shown = compact(text);
        return added.stream().map(Review::compact).filter(line -> line.length() >= TELLING).anyMatch(shown::contains);
    }

    private static String compact(String text) {
        return SPACE.matcher(text).replaceAll("");
    }
}
