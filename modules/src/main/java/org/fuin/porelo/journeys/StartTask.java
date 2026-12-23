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

/** A person gives an agent a request for a repository they have checked out. */
@Step(value = "the person starts task {task} in {repository} on {surface} with the request {request}",
        surface = TaskSurface.class)
final class StartTask implements Module {

    private final Workstation workstation;

    StartTask(Workstation workstation) {
        this.workstation = workstation;
    }

    /** The entry shows that there is no such task, and Porelo refuses a second one with the same name. */
    @Override
    public boolean repeatable() {
        return true;
    }

    @Override
    public Entry entry(Context context) {
        final Path checkout = workstation.checkout(context.value("repository"));
        final Porelo porelo = context.reader(Porelo.class);
        return Entry.require(Condition.equal("changes in the checkout", "",
                        () -> context.reader(Git.class).changes(checkout)))
                .and(Condition.equal("task", Optional.empty(), () -> porelo.task(context.value("task"))));
    }

    @Override
    public void act(Context context) throws Exception {
        final String task = context.value("task");
        final String repository = context.value("repository");
        context.saveResult(Results.repository(task), repository);
        context.creates(PoreloProject.REPOSITORY, repository);
        context.creates(PoreloProject.TASK, task);
        context.surface(TaskSurface.class).start(task, workstation.checkout(repository), context.value("request"));
    }

    @Override
    public Outcome outcome(Context context) {
        final String task = context.value("task");
        final String repository = context.value("repository");
        final Porelo porelo = context.reader(Porelo.class);
        final Porelo.Task expected =
                new Porelo.Task(workstation.container(task), Workstation.PROJECT, repository, true);
        return Outcome.temporary(Condition.equal("task", Optional.of(expected), () -> porelo.task(task)))
                .and(Outcome.lasting(
                        Condition.equal("repositories in default", List.of(repository), porelo::repositories)));
    }
}
