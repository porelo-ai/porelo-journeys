package org.fuin.porelo.journeys;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.ModuleKind;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;
import org.fuin.provewalk.surface.cli.Command;
import org.fuin.provewalk.surface.cli.CommandLine;

/** Creates the repository a person already has: a remote with a history, and a clone of it. */
@Step("the existing Maven repository {repository}")
final class ExistingRepository implements Module {

    private final Workstation workstation;

    ExistingRepository(Workstation workstation) {
        this.workstation = workstation;
    }

    @Override
    public ModuleKind kind() {
        return ModuleKind.ENVIRONMENT;
    }

    /** The entry shows that nothing of an earlier attempt exists. */
    @Override
    public boolean repeatable() {
        return true;
    }

    @Override
    public Entry entry(Context context) {
        final String repository = context.value("repository");
        return Entry.require("the checkout does not exist", () -> Files.notExists(workstation.checkout(repository)))
                .and(Condition.that("the origin does not exist",
                        () -> Files.notExists(workstation.origin(repository))));
    }

    @Override
    public void act(Context context) throws Exception {
        final String repository = context.value("repository");
        final Path checkout = workstation.checkout(repository);
        final Path origin = workstation.origin(repository);

        context.creates(PoreloProject.ORIGIN, repository);
        context.creates(PoreloProject.CHECKOUT, repository);
        git(workstation.home(), "init", "--quiet", "--bare", "--initial-branch=main", origin.toString());
        git(workstation.home(), "clone", "--quiet", origin.toString(), checkout.toString());
        git(checkout, "switch", "--quiet", "--orphan", "main");
        Files.writeString(checkout.resolve(".gitignore"), "target/\n");
        commit(checkout, "Ignore build output");
        TestData.copyRepository(repository, checkout);
        commit(checkout, "Add the greeting");
        git(checkout, "push", "--quiet", "--set-upstream", "origin", "main");

        context.saveResult(Results.initialCommit(repository), context.reader(Git.class).head(checkout));
    }

    @Override
    public Outcome outcome(Context context) {
        final String repository = context.value("repository");
        final Path checkout = workstation.checkout(repository);
        final Git git = context.reader(Git.class);
        return Outcome.lasting(Condition.equal("changes in the checkout", "", () -> git.changes(checkout)))
                .and(Outcome.lasting("the checkout matches its origin",
                        () -> git.branches(workstation.origin(repository))
                                .equals(Map.of("refs/heads/main", git.head(checkout)))));
    }

    private static void commit(Path checkout, String message) throws Exception {
        git(checkout, "add", "--all");
        // Independent of what the account configures for its own commits.
        git(checkout, "-c", "user.name=Example Person", "-c", "user.email=person@example.com",
                "-c", "commit.gpgsign=false", "commit", "--quiet", "--message", message);
    }

    private static void git(Path directory, String... arguments) throws Exception {
        final String[] words = new String[arguments.length + 1];
        words[0] = "git";
        System.arraycopy(arguments, 0, words, 1, arguments.length);
        CommandLine.unrecorded().run(Command.of(words).in(directory)).orThrow();
    }
}
