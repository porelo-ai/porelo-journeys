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

/** The new code exists, but it has not touched the person's repository. */
@Step("the change of {task} waits at the gate")
final class ChangeWaitsAtGate implements Module {

    private final Workstation workstation;

    ChangeWaitsAtGate(Workstation workstation) {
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
        // Nobody acts: the change must stay where it is.
    }

    @Override
    public Outcome outcome(Context context) throws Exception {
        final String task = context.value("task");
        final String repository = context.result(Results.repository(task));
        final String initial = context.result(Results.initialCommit(repository));
        final String delivered = context.result(Results.deliveredCommit(task));
        final String patch = TestData.change(context.result(Results.change(task)));
        final Path checkout = workstation.checkout(repository);
        final Git git = context.reader(Git.class);
        return Outcome.temporary(Condition.equal("commit waiting at the gate", Optional.of(delivered),
                        () -> context.reader(Gate.class).waiting(repository, task)))
                .and(Outcome.temporary(Condition.equal("files changed by the waiting commit",
                        TestData.changedFiles(patch),
                        () -> git.changedFiles(workstation.mirror(repository), initial, delivered))))
                .and(Outcome.lasting(Condition.equal("commit in the checkout", initial, () -> git.head(checkout))))
                .and(Outcome.lasting(Condition.equal("changes in the checkout", "", () -> git.changes(checkout))))
                .and(Outcome.temporary(Condition.equal("branches in the origin",
                        Map.of("refs/heads/main", initial),
                        () -> git.branches(workstation.origin(repository)))));
    }
}
