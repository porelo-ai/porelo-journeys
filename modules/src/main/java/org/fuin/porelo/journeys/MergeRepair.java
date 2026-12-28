package org.fuin.porelo.journeys;

import java.nio.file.Path;
import java.time.Duration;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person takes the approved commit into the branch of the pull request, on this PC only. */
@Step(value = "the person merges the repair of {task} into the branch of the pull request on {surface}",
        surface = ReviewSurface.class)
final class MergeRepair implements Module {

    private final Workstation workstation;

    /** How long the IDE may need after its dialog has closed. */
    private final Duration limit;

    MergeRepair(Workstation workstation, Duration limit) {
        this.workstation = workstation;
        this.limit = limit;
    }

    @Override
    public Entry entry(Context context) {
        final String repository = repository(context);
        return Entry.require(Condition.equal("commit that is checked out", context.result(Results.initialCommit(repository)),
                        () -> context.reader(Git.class).head(workstation.checkout(repository))))
                .and(PullRequests.nothingPushed(context, repository, workstation.checkout(repository)));
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(ReviewSurface.class).merge(workstation.checkout(repository(context)),
                Review.branch(context.value("task")));
    }

    @Override
    public Outcome outcome(Context context) {
        final String repository = repository(context);
        final Path checkout = workstation.checkout(repository);
        final Git git = context.reader(Git.class);
        return Outcome.lasting(Condition.equal("commit that is checked out",
                        context.result(Results.reviewedCommit(context.value("task"))), () -> git.head(checkout))).within(limit)
                .and(Outcome.lasting(Condition.equal("branch that is checked out", Fault.BRANCH,
                        () -> git.currentBranch(checkout))))
                .and(Outcome.temporary(PullRequests.nothingPushed(context, repository, checkout)));
    }

    private static String repository(Context context) {
        return context.result(Results.repository(context.value("task")));
    }
}
