package org.fuin.porelo.journeys;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.ModuleKind;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;
import org.fuin.provewalk.surface.cli.Command;
import org.fuin.provewalk.surface.cli.CommandLine;

/** Creates a repository of a colleague at the forge, with a pull request that has two mistakes, and a checkout of its branch. */
@Step("the pull request {title} of a colleague in the repository {repository}")
final class OpenPullRequest implements Module {

    private static final Set<String> BRANCHES = Set.of("main", Fault.BRANCH);

    private static final long LOOK_AGAIN_MILLIS = 200;

    private final Workstation workstation;

    /** How long the forge may need until it shows something new. */
    private final Duration limit;

    OpenPullRequest(Workstation workstation, Duration limit) {
        this.limit = limit;
        this.workstation = workstation;
    }

    @Override
    public ModuleKind kind() {
        return ModuleKind.ENVIRONMENT;
    }

    @Override
    public Entry entry(Context context) {
        return Entry.require(Condition.equal("missing for the forge", List.of(), () -> context.reader(Forge.class).missing()))
                .and(Condition.that("the forge has no such repository",
                        () -> !context.reader(Forge.class).exists(context.value("repository"))))
                .and(Condition.that("the checkout does not exist", () -> Files.notExists(checkout(context))));
    }

    @Override
    public void act(Context context) throws Exception {
        final String repository = context.value("repository");
        final String title = context.value("title");
        final Forge forge = context.reader(Forge.class);
        final Path checkout = checkout(context);
        final Git git = context.reader(Git.class);

        context.creates(PoreloProject.FORGE_REPOSITORY, repository);
        forge.create(repository);
        context.creates(PoreloProject.CHECKOUT, repository);
        Files.createDirectories(checkout);
        git(checkout, "init", "--quiet", "--initial-branch", "main");
        git(checkout, "remote", "add", "origin", forge.remote(repository));
        commit(checkout, ".gitignore", Fault.IGNORED, "Ignore the files of the IDE");
        commit(checkout, "README.md", Fault.README, "Describe the project");
        push(checkout, forge, "main");
        git(checkout, "switch", "--quiet", "--create", Fault.BRANCH);
        commit(checkout, Fault.FILE, Fault.CODE, title);
        push(checkout, forge, Fault.BRANCH);

        // Saved before the pull request exists: a run that ends right after it goes on without this action.
        context.saveResult(Results.mainCommit(repository), git.branch(checkout, "main").orElseThrow());
        context.saveResult(Results.initialCommit(repository), git.head(checkout));
        context.saveResult(Results.mainFile(repository), Fault.FILE);
        context.saveResult(Results.workingBranch(repository), Fault.BRANCH);
        context.saveResult(Results.changes(repository), "");

        awaitBranches(forge, repository);
        forge.openPullRequest(repository, title, "Invoices can have a discount, and we can show the average price.",
                Fault.BRANCH);
    }

    @Override
    public Outcome outcome(Context context) {
        final Git git = context.reader(Git.class);
        final Forge forge = context.reader(Forge.class);
        return Outcome.temporary(Condition.equal("branches at the forge", BRANCHES,
                        () -> forge.branches(PullRequests.forgeName(context, checkout(context))).keySet())).within(limit)
                .and(Outcome.temporary(Condition.equal("comments at the pull request", List.of(),
                        () -> PullRequests.comments(context, checkout(context)))))
                .and(Outcome.lasting(Condition.equal("branch that is checked out", Fault.BRANCH,
                        () -> git.currentBranch(checkout(context)))))
                .and(Outcome.lasting(Condition.equal("changes in the checkout", "", () -> git.changes(checkout(context)))));
    }

    private Path checkout(Context context) {
        return workstation.checkout(context.value("repository"));
    }

    private static void commit(Path checkout, String file, String content, String title) throws Exception {
        final Path path = checkout.resolve(file);
        Workstation.createDirectoryOf(path);
        Files.writeString(path, content);
        git(checkout, "add", file);
        git(checkout, "-c", "user.name=Kim Berger", "-c", "user.email=kim.berger@example.com", "-c", "commit.gpgsign=false",
                "commit", "--quiet", "--message", title);
    }

    /** The forge learns of a pushed branch a moment after the push, which took up to 2 s, and refuses a pull request until then. */
    private void awaitBranches(Forge forge, String repository) throws Exception {
        final long end = System.nanoTime() + limit.toNanos();
        while (!forge.branches(repository).keySet().equals(BRANCHES)) {
            if (System.nanoTime() > end) {
                throw new IOException("The forge does not show the pushed branches after " + limit.toSeconds() + " s, only "
                        + forge.branches(repository).keySet());
            }
            Thread.sleep(LOOK_AGAIN_MILLIS);
        }
    }

    private static void push(Path checkout, Forge forge, String branch) throws Exception {
        git(checkout, "-c", "include.path=" + forge.gitSettings(), "push", "--quiet", "--set-upstream", "origin", branch);
    }

    private static void git(Path checkout, String... arguments) throws Exception {
        CommandLine.unrecorded().run(Command.of("git").with(arguments).in(checkout)).orThrow();
    }
}
