package org.fuin.porelo.journeys;

import java.nio.file.Path;
import java.time.Duration;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person brings the approved commit to the pull request. Porelo never does that by itself. */
@Step(value = "the person pushes the repair of {task} to the pull request on {surface}", surface = ReviewSurface.class)
final class PushRepair implements Module {

    private final Workstation workstation;

    /** How long the forge may need until it shows something new. */
    private final Duration limit;

    PushRepair(Workstation workstation, Duration limit) {
        this.workstation = workstation;
        this.limit = limit;
    }

    @Override
    public Entry entry(Context context) {
        final String repository = repository(context);
        final Path checkout = workstation.checkout(repository);
        return Entry.require(Condition.equal("commit that is checked out",
                        context.result(Results.reviewedCommit(context.value("task"))),
                        () -> context.reader(Git.class).head(checkout)))
                .and(PullRequests.nothingPushed(context, repository, checkout));
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(ReviewSurface.class).push(workstation.checkout(repository(context)), Fault.BRANCH);
    }

    @Override
    public Outcome outcome(Context context) {
        final String repository = repository(context);
        return Outcome.lasting(PullRequests.branches(context, repository, workstation.checkout(repository),
                context.result(Results.reviewedCommit(context.value("task"))))).within(limit);
    }

    private static String repository(Context context) {
        return context.result(Results.repository(context.value("task")));
    }
}
