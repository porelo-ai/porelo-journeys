package org.fuin.porelo.journeys;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.fuin.provewalk.surface.cli.Command;
import org.fuin.provewalk.surface.cli.CommandFailedException;
import org.fuin.provewalk.surface.cli.CommandLine;

/** Reads Git repositories without changing them. */
public final class Git {

    private final CommandLine commandLine = CommandLine.unrecorded();

    /** The commit that is checked out. */
    String head(Path repository) throws IOException, InterruptedException, CommandFailedException {
        return git(repository, "rev-parse", "HEAD").strip();
    }

    /** Uncommitted and untracked files as Git prints them; empty if the checkout is clean. */
    String changes(Path checkout) throws IOException, InterruptedException, CommandFailedException {
        // Without optional locks, so that reading never collides with a program using the checkout.
        return git(checkout, "--no-optional-locks", "status", "--porcelain").strip();
    }

    /** All branches with their commits. */
    Map<String, String> branches(Path repository) throws IOException, InterruptedException, CommandFailedException {
        return refs(repository, "refs/heads/");
    }

    /** The commit a full ref points to. */
    Optional<String> ref(Path repository, String ref)
            throws IOException, InterruptedException, CommandFailedException {
        return Optional.ofNullable(refs(repository, ref).get(ref));
    }

    /** The parents of a commit. */
    List<String> parents(Path repository, String commit)
            throws IOException, InterruptedException, CommandFailedException {
        final String line = git(repository, "rev-list", "--parents", "-n", "1", commit).strip();
        final List<String> commits = List.of(line.split(" "));
        return commits.subList(1, commits.size());
    }

    /** The files that differ between two commits. */
    Set<String> changedFiles(Path repository, String from, String to)
            throws IOException, InterruptedException, CommandFailedException {
        return new TreeSet<>(git(repository, "diff", "--name-only", "--no-renames", from, to).lines().toList());
    }

    private Map<String, String> refs(Path repository, String pattern)
            throws IOException, InterruptedException, CommandFailedException {
        final Map<String, String> refs = new TreeMap<>();
        git(repository, "for-each-ref", "--format=%(objectname) %(refname)", pattern).lines()
                .map(line -> line.split(" ", 2)).forEach(parts -> refs.put(parts[1], parts[0]));
        return refs;
    }

    private String git(Path repository, String... arguments)
            throws IOException, InterruptedException, CommandFailedException {
        final List<String> words = new ArrayList<>(List.of("git", "-C", repository.toString()));
        words.addAll(List.of(arguments));
        return commandLine.run(Command.of(words.toArray(String[]::new))).orThrow().out();
    }
}
