package org.fuin.porelo.journeys;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Outcome;

/** What the ways to start a task have in common. */
final class StartedTask {

    /** The only change in the checkout, as Git names it: the setup that Porelo writes there, for the person to commit. */
    static final String SETUP_ADDED = "?? " + Setup.FILE;

    private final Workstation workstation;

    private final Example example;

    StartedTask(Workstation workstation, Example example) {
        this.workstation = workstation;
        this.example = example;
    }

    Path checkout(Context context) {
        return workstation.checkout(context.value("repository"));
    }

    /**
     * There is no such task yet.
     *
     * @param changes Changes in the checkout, as git names them.
     */
    Entry entry(Context context, String changes) {
        final Porelo porelo = context.reader(Porelo.class);
        return Entry.require(Condition.equal("changes in the checkout", changes,
                        () -> context.reader(Git.class).changes(checkout(context))))
                .and(Condition.equal("task", Optional.empty(), () -> porelo.task(context.value("task"))));
    }

    /** Must be called before the task is started. */
    void register(Context context) {
        final String task = context.value("task");
        final String repository = context.value("repository");
        context.saveResult(Results.repository(task), repository);
        context.creates(PoreloProject.REPOSITORY, repository);
        context.creates(PoreloProject.TASK, task);
    }

    Outcome outcome(Context context) {
        final String task = context.value("task");
        final String repository = context.value("repository");
        final Porelo porelo = context.reader(Porelo.class);
        return Outcome.temporary(Condition.equal("repository of the running task in " + Workstation.PROJECT,
                        Optional.of(repository),
                        () -> porelo.task(task).filter(Porelo.Task::running)
                                .filter(found -> found.project().equals(Workstation.PROJECT))
                                .map(Porelo.Task::repository)))
                .and(Outcome.temporary(Condition.equal("Java version in the container", Optional.of(example.java()),
                        () -> context.reader(TaskContainer.class).java(task))))
                .and(Outcome.lasting(Condition.equal("changes in the checkout", SETUP_ADDED,
                        () -> context.reader(Git.class).changes(checkout(context)))))
                .and(Outcome.lasting(
                        Condition.equal("repositories in default", List.of(repository), porelo::repositories)));
    }
}
