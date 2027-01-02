package org.fuin.porelo.journeys;

import java.nio.file.Path;
import java.util.List;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.ModuleKind;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The forge has what the person has decided, and nothing else. */
@Step("only the released comment and the repair of {task} are at the pull request in {repository}")
final class PullRequestIsReviewed implements Module {

    private final Workstation workstation;

    PullRequestIsReviewed(Workstation workstation) {
        this.workstation = workstation;
    }

    @Override
    public ModuleKind kind() {
        return ModuleKind.WAIT;
    }

    @Override
    public Entry entry(Context context) {
        return Entry.none();
    }

    /** The person has decided everything. */
    @Override
    public void act(Context context) throws Exception {
        final String task = context.value("task");
        SimulatedCourse.await(context, task);
        if (context.reader(SimulatedModel.class).isChosen()) {
            SimulatedCourse.save(context, List.of(SimulatedCourse.files(context, task,
                    workstation.checkout(context.value("repository")), context.result(Results.reviewedCommit(task)))));
        }
    }

    @Override
    public Outcome outcome(Context context) throws Exception {
        final String task = context.value("task");
        final Path checkout = workstation.checkout(context.value("repository"));
        final Git git = context.reader(Git.class);
        return SimulatedCourse.complete(context, task, Outcome.lasting(Condition.equal("comments at the pull request",
                        List.of(context.result(Results.rewordedComment(task))), () -> PullRequests.comments(context, checkout)))
                .and(Outcome.lasting(PullRequests.branches(context, context.value("repository"), checkout,
                        context.result(Results.reviewedCommit(task)))))
                .and(Outcome.lasting(Condition.equal("commit that is checked out",
                        context.result(Results.reviewedCommit(task)), () -> git.head(checkout))))
                .and(Outcome.lasting(Condition.equal("branch that is checked out", Fault.BRANCH,
                        () -> git.currentBranch(checkout))))
                .and(Outcome.lasting(Condition.equal("changes in the checkout", "", () -> git.changes(checkout)))));
    }
}
