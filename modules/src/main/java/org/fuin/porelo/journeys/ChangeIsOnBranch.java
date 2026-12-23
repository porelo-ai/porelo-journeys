package org.fuin.porelo.journeys;

import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.ModuleKind;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** Exactly the reviewed commit has reached the person's repository, and nothing else has changed or was pushed. */
@Step("the change of {task} is on its own branch in {repository}")
final class ChangeIsOnBranch implements Module {

    private final Workstation workstation;

    ChangeIsOnBranch(Workstation workstation) {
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

    @Override
    public void act(Context context) {
        // The approval has done everything.
    }

    @Override
    public Outcome outcome(Context context) {
        final String task = context.value("task");
        final String repository = context.value("repository");
        final String initial = context.result(Results.initialCommit(repository));
        final Path checkout = workstation.checkout(repository);
        final Git git = context.reader(Git.class);
        return Outcome.lasting(Condition.equal("commit on the branch " + Review.branch(task),
                        Optional.of(context.result(Results.reviewedCommit(task))),
                        () -> git.branch(checkout, Review.branch(task))))
                .and(Outcome.lasting(Condition.equal("commit on the branch main", Optional.of(initial),
                        () -> git.branch(checkout, "main"))))
                .and(Outcome.lasting(Condition.equal("branch that is checked out", "main", () -> git.currentBranch(checkout))))
                .and(Outcome.lasting(Condition.equal("changes in the checkout", StartedTask.SETUP_ADDED,
                        () -> git.changes(checkout))))
                .and(Outcome.lasting(Condition.equal("branches in the origin", Map.of("refs/heads/main", initial),
                        () -> git.branches(workstation.origin(repository)))));
    }
}
