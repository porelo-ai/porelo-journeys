package org.fuin.porelo.journeys;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** An agent reviews a pull request. It writes comments and repairs what is wrong, but nothing leaves the PC. */
@Step(value = "the person lets the agent of {task} review the pull request in {repository} on {surface} and asks {request}",
        surface = WindowSurface.class)
final class LetAgentReview implements Module {

    private final Workstation workstation;

    /** How long what the agent handed in may need after its end. */
    private final Duration limit;

    LetAgentReview(Workstation workstation, Duration limit) {
        this.workstation = workstation;
        this.limit = limit;
    }

    @Override
    public Entry entry(Context context) {
        final Porelo porelo = context.reader(Porelo.class);
        return Entry.require("a pull request is chosen",
                        () -> !context.surface(WindowSurface.class).chosenPullRequest().isEmpty())
                .and(Condition.equal("task " + context.value("task"), Optional.empty(),
                        () -> porelo.task(context.value("task"))))
                .and(Condition.equal("changes in the checkout", "",
                        () -> context.reader(Git.class).changes(checkout(context))));
    }

    @Override
    public void act(Context context) throws Exception {
        final String task = context.value("task");
        final String repository = context.value("repository");
        context.creates(PoreloProject.REPOSITORY, repository);
        context.creates(PoreloProject.TASK, task);
        context.saveResult(Results.repository(task), repository);
        context.surface(WindowSurface.class).review(context.value("request"));
    }

    /** What an agent finds beyond the two mistakes, and how it repairs them, is its own choice. */
    @Override
    public Outcome outcome(Context context) throws Exception {
        final String task = context.value("task");
        final String repository = context.value("repository");
        final Path checkout = checkout(context);
        final Path mirror = workstation.mirror(repository);
        final Porelo porelo = context.reader(Porelo.class);
        final Gate gate = context.reader(Gate.class);
        final Git git = context.reader(Git.class);
        return SimulatedCourse.complete(context, task, Outcome.temporary(Condition.equal("mistakes without a waiting comment", List.of(),
                        () -> Fault.withoutComment(porelo.heldComments(task)))).within(limit)
                .and(Outcome.temporary("a commit waits at the gate", () -> gate.waiting(repository, task).isPresent())
                        .within(limit))
                .and(Outcome.temporary("the waiting commit builds on the pull request and changes " + Fault.FILE, () -> {
                    final String waiting = gate.waiting(repository, task).orElseThrow();
                    return git.descends(mirror, git.head(checkout), waiting)
                            && git.changedFiles(mirror, git.head(checkout), waiting).contains(Fault.FILE);
                }))
                .and(Outcome.temporary(Condition.equal("mistakes that are still in the waiting commit", List.of(),
                        () -> Fault.in(git.file(mirror, gate.waiting(repository, task).orElseThrow(), Fault.FILE)))))
                .and(Outcome.temporary(Condition.equal("comments at the pull request", List.of(),
                        () -> PullRequests.comments(context, checkout))))
                .and(Outcome.temporary(PullRequests.nothingPushed(context, repository, checkout)))
                .and(Outcome.lasting(Condition.equal("changes in the checkout", "", () -> git.changes(checkout)))));
    }

    private Path checkout(Context context) {
        return workstation.checkout(context.value("repository"));
    }
}
