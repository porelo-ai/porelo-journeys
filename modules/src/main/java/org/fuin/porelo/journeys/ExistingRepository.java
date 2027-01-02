package org.fuin.porelo.journeys;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.ModuleKind;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;
import org.fuin.provewalk.surface.cli.Command;
import org.fuin.provewalk.surface.cli.CommandLine;

/** Creates the repository a person already has: a remote with its history, and a clone of it. */
@Step("the existing Maven repository {repository}")
final class ExistingRepository implements Module {

    /** Cloning over a slow connection. */
    private static final Duration LIMIT = Duration.ofMinutes(2);

    private static final String OWN_SETUP = ".porelo.yml";

    private final Workstation workstation;

    private final Example example;

    ExistingRepository(Workstation workstation, Example example) {
        this.workstation = workstation;
        this.example = example;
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
        return Entry.require(Condition.equal("example repository", example.name(), () -> repository))
                .and(Condition.that("the person has built the project before, so its parents are in the local Maven repository",
                        () -> example.parents().stream()
                                .allMatch(file -> Files.exists(workstation.mavenRepository().resolve(file)))))
                .and(Condition.that("the checkout does not exist", () -> Files.notExists(workstation.checkout(repository))))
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
        git(workstation.home(), "clone", "--quiet", "--bare", "--no-tags", "--single-branch", "--branch", "main",
                example.source(), origin.toString());
        // Always the same state, and nothing that leads back to the public repository.
        git(origin, "update-ref", "refs/heads/main", example.commit());
        git(origin, "remote", "remove", "origin");
        git(workstation.home(), "clone", "--quiet", origin.toString(), checkout.toString());

        if (context.reader(SimulatedModel.class).isChosen()) {
            writeSwitches(checkout);
        }

        context.saveResult(Results.initialCommit(repository), context.reader(Git.class).head(checkout));
    }

    @Override
    public Outcome outcome(Context context) {
        final String repository = context.value("repository");
        final Path checkout = workstation.checkout(repository);
        final Git git = context.reader(Git.class);
        // Porelo adds its setup to the checkout later.
        return Outcome.temporary(Condition.equal("changes in the checkout", "", () -> git.changes(checkout)))
                .and(Outcome.lasting("the checkout matches its origin",
                        () -> git.branches(workstation.origin(repository))
                                .equals(Map.of("refs/heads/main", git.head(checkout)))));
    }

    /**
     * Gives the agent its switches by the file in which a person adds to the project's setup for themselves. Git is told to
     * leave it out, as Porelo does it. The question for the setup covers it.
     */
    private static void writeSwitches(Path checkout) throws IOException {
        final String switches = new TreeMap<>(SimulatedModel.SWITCHES).entrySet().stream()
                .map(each -> "    " + each.getKey() + ": \"" + each.getValue() + "\"\n").collect(Collectors.joining());
        Files.writeString(checkout.resolve(OWN_SETUP), "image:\n  env:\n" + switches);
        Files.writeString(checkout.resolve(".git/info/exclude"), "/" + OWN_SETUP + "\n", StandardOpenOption.CREATE,
                StandardOpenOption.APPEND);
    }

    private static void git(Path directory, String... arguments) throws Exception {
        CommandLine.unrecorded().run(Command.of("git").with(arguments).in(directory).within(LIMIT)).orThrow();
    }
}
