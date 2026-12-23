package org.fuin.porelo.journeys;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;
import org.fuin.provewalk.surface.cli.CommandLine;

/**
 * Plays the agent's part with a prepared change. The container, the gate, and the push are real; only the thinking is
 * replaced.
 */
@Step("the agent of {task} delivers the change {change}")
final class AgentDeliversChange implements Module {

    /** Reads the patch from standard input and prints the new commit. */
    private static final String DELIVER = """
            cd /workspace
            git apply --index -
            git -c user.name=agent -c user.email=agent@localhost commit --quiet --message 'Greet a person by name'
            timeout 20 git push --quiet porelo "HEAD:$PORELO_TASK_REF"
            git rev-parse HEAD
            """;

    private final Workstation workstation;

    AgentDeliversChange(Workstation workstation) {
        this.workstation = workstation;
    }

    /** The entry shows that nothing waits at the gate. */
    @Override
    public boolean repeatable() {
        return true;
    }

    @Override
    public Entry entry(Context context) {
        final String task = context.value("task");
        final String repository = context.result(Results.repository(task));
        return Entry.require("the task is running", () -> context.reader(Porelo.class).task(task)
                        .map(Porelo.Task::running).orElse(false))
                .and(Condition.equal("commit waiting at the gate", Optional.empty(),
                        () -> context.reader(Gate.class).waiting(repository, task)));
    }

    @Override
    public void act(Context context) throws Exception {
        final String task = context.value("task");
        final String change = context.value("change");
        final String commit = context.reader(TaskContainer.class).script(
                CommandLine.recordedIn(context.timeline()), task, DELIVER, TestData.change(change)).strip();
        context.saveResult(Results.change(task), change);
        context.saveResult(Results.deliveredCommit(task), commit);
    }

    @Override
    public Outcome outcome(Context context) {
        final String task = context.value("task");
        final String repository = context.result(Results.repository(task));
        final Path mirror = workstation.mirror(repository);
        final Gate gate = context.reader(Gate.class);
        return Outcome.temporary("a commit waits at the gate", () -> gate.waiting(repository, task).isPresent())
                .and(Outcome.temporary(Condition.equal("parents of the waiting commit",
                        List.of(context.result(Results.initialCommit(repository))),
                        () -> context.reader(Git.class)
                                .parents(mirror, gate.waiting(repository, task).orElseThrow()))));
    }
}
