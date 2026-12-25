package org.fuin.porelo.journeys;

import java.nio.file.Path;
import java.util.Optional;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.ModuleKind;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The task of several repositories is there, read without the window that started it. */
@Step("the task {task} runs")
final class TaskRuns implements Module {

    private final Workstation workstation;

    TaskRuns(Workstation workstation) {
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
        // Nobody acts.
    }

    @Override
    public Outcome outcome(Context context) {
        final String task = context.value("task");
        final Path checkout = workstation.newCheckout(task);
        final Git git = context.reader(Git.class);
        return Outcome.temporary(Condition.equal("repository of the running task in " + Workstation.PROJECT, Optional.of(task),
                        () -> context.reader(Porelo.class).task(task).filter(Porelo.Task::running)
                                .filter(found -> found.project().equals(Workstation.PROJECT)).map(Porelo.Task::repository)))
                .and(Outcome.lasting(Condition.that("the checkout has a directory for every chosen repository",
                        () -> git.directories(checkout).equals(Results.names(context.result(Results.directories(task)))))))
                .and(Outcome.lasting(Condition.equal("changes in the checkout", "", () -> git.changes(checkout))));
    }
}
