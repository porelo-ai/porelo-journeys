package org.fuin.porelo.journeys;

import java.time.Duration;
import java.util.Optional;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person approves the commit they have read. */
@Step(value = "the person approves {task} on {surface}", surface = ReviewSurface.class)
final class ApproveChange implements Module {

    /** Passing the commit on took less than a second. The rest is for a slow machine. */
    private static final Duration LIMIT = Duration.ofSeconds(30);

    private final Workstation workstation;

    private final Example example;

    ApproveChange(Workstation workstation, Example example) {
        this.workstation = workstation;
        this.example = example;
    }

    /** The entry shows that no earlier approval has arrived: the same commit still waits, and nobody has its branch. */
    @Override
    public boolean repeatable() {
        return true;
    }

    @Override
    public Entry entry(Context context) {
        final String task = context.value("task");
        final String repository = context.result(Results.repository(task));
        return Entry.require(Condition.equal("commit that waits at the gate",
                        Optional.of(context.result(Results.reviewedCommit(task))),
                        () -> context.reader(Gate.class).waiting(repository, task)))
                .and(Condition.equal("commit on the branch " + Review.branch(task), Optional.empty(),
                        () -> context.reader(Git.class).branch(workstation.checkout(repository), Review.branch(task))));
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(ReviewSurface.class).approve(Review.of(context, workstation, example,
                context.result(Results.reviewedCommit(context.value("task")))));
    }

    @Override
    public Outcome outcome(Context context) {
        final String task = context.value("task");
        final String repository = context.result(Results.repository(task));
        return Outcome.lasting(Condition.equal("commit that waits at the gate", Optional.empty(),
                () -> context.reader(Gate.class).waiting(repository, task))).within(LIMIT);
    }
}
