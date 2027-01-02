package org.fuin.porelo.journeys;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.fuin.provewalk.surface.cli.Command;
import org.fuin.provewalk.surface.cli.CommandFailedException;
import org.fuin.provewalk.surface.cli.CommandLine;
import org.fuin.provewalk.surface.cli.CommandResult;

/** Reads Git repositories without changing them. */
public final class Git {

    private final CommandLine commandLine = CommandLine.unrecorded();

    /** The commit that is checked out. */
    String head(Path repository) throws IOException, InterruptedException, CommandFailedException {
        return git(repository, "rev-parse", "HEAD").strip();
    }

    /** The address of the person's remote. */
    String origin(Path checkout) throws IOException, InterruptedException, CommandFailedException {
        return git(checkout, "remote", "get-url", "origin").strip();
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

    /** The names of all branches. */
    Set<String> branchNames(Path repository) throws IOException, InterruptedException, CommandFailedException {
        final Set<String> names = new TreeSet<>();
        branches(repository).keySet().forEach(ref -> names.add(ref.substring("refs/heads/".length())));
        return names;
    }

    /** The newest commit of a branch. */
    Optional<String> branch(Path repository, String name)
            throws IOException, InterruptedException, CommandFailedException {
        return ref(repository, "refs/heads/" + name);
    }

    /** The branch that is checked out. */
    String currentBranch(Path checkout) throws IOException, InterruptedException, CommandFailedException {
        return git(checkout, "symbolic-ref", "--short", "HEAD").strip();
    }

    /** The lines that a file has in one commit and did not have in another. */
    List<String> addedLines(Path repository, String from, String to, String file)
            throws IOException, InterruptedException, CommandFailedException {
        return git(repository, "diff", "--unified=0", "--no-color", "--no-ext-diff", from, to, "--", file).lines()
                .filter(line -> line.startsWith("+") && !line.startsWith("+++")).map(line -> line.substring(1)).toList();
    }

    /** The content of a file in a commit. */
    String file(Path repository, String commit, String file) throws IOException, InterruptedException, CommandFailedException {
        return git(repository, "show", commit + ":" + file);
    }

    /** The directories at the top of the commit that is checked out. */
    Set<String> directories(Path checkout) throws IOException, InterruptedException, CommandFailedException {
        return new TreeSet<>(git(checkout, "ls-tree", "-d", "--name-only", "HEAD").lines().toList());
    }

    /** The id of a commit's files, which is the same for the same files whenever they were committed. */
    String tree(Path repository, String commit) throws IOException, InterruptedException, CommandFailedException {
        return git(repository, "rev-parse", commit + "^{tree}").strip();
    }

    /** The commit a full ref points to. */
    Optional<String> ref(Path repository, String ref)
            throws IOException, InterruptedException, CommandFailedException {
        return Optional.ofNullable(refs(repository, ref).get(ref));
    }

    /** Whether a commit has another one in its history. */
    boolean descends(Path repository, String ancestor, String commit)
            throws IOException, InterruptedException, CommandFailedException {
        final CommandResult result = commandLine.run(
                command(repository).with("merge-base", "--is-ancestor", ancestor, commit));
        // 1 is the answer "no"; anything else means that Git could not tell.
        return result.exitCode() != 1 && result.orThrow().exitCode() == 0;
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
        return commandLine.run(command(repository).with(arguments)).orThrow().out();
    }

    private static Command command(Path repository) {
        return Command.of("git", "-C", repository.toString());
    }
}
