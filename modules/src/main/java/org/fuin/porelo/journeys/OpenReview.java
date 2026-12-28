package org.fuin.porelo.journeys;

import java.util.Optional;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person opens the waiting change and sees exactly what Git says about it. */
@Step(value = "the person opens the review of {task} on {surface}", surface = ReviewSurface.class)
final class OpenReview implements Module {

    private final Workstation workstation;

    private final Example example;

    OpenReview(Workstation workstation, Example example) {
        this.workstation = workstation;
        this.example = example;
    }

    /** It only looks. */
    @Override
    public boolean repeatable() {
        return true;
    }

    @Override
    public Entry entry(Context context) {
        return Entry.require("a commit waits at the gate", () -> waiting(context).isPresent());
    }

    @Override
    public void act(Context context) throws Exception {
        final String commit = waiting(context).orElseThrow();
        context.saveResult(Results.reviewedCommit(context.value("task")), commit);
        context.surface(ReviewSurface.class).openReview(Review.of(context, workstation, example, commit));
    }

    /** Nothing is read before it is asked for: a resumed run asks only for lasting outcomes, and here is none. */
    @Override
    public Outcome outcome(Context context) throws Exception {
        final String task = context.value("task");
        final String repository = context.result(Results.repository(task));
        return Outcome.temporary(Condition.that("the review lists the files that the waiting commit changes",
                        () -> context.surface(ReviewSurface.class).shownFiles().equals(
                                context.reader(Git.class).changedFiles(workstation.mirror(repository),
                                        context.result(Results.initialCommit(repository)), waiting(context).orElseThrow()))))
                .and(Outcome.temporary("the difference shows what the waiting commit adds to "
                                + Review.mainFile(context, repository, example),
                        () -> Review.of(context, workstation, example, waiting(context).orElseThrow())
                                .isIn(context.surface(ReviewSurface.class).shownDifference())));
    }

    private static Optional<String> waiting(Context context) throws Exception {
        final String task = context.value("task");
        return context.reader(Gate.class).waiting(context.result(Results.repository(task)), task);
    }
}
