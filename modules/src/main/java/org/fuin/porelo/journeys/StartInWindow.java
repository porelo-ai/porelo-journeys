package org.fuin.porelo.journeys;

import java.util.Optional;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person starts the prepared task. Its name is the one of the new checkout. */
@Step(value = "the person chooses the agent and starts the task {task} on {surface}", surface = WindowSurface.class)
final class StartInWindow implements Module {

    @Override
    public Entry entry(Context context) {
        final String task = context.value("task");
        return Entry.require(Condition.equal("name of the new checkout", task,
                        () -> context.surface(WindowSurface.class).checkoutName()))
                .and(Condition.equal("task", Optional.empty(), () -> context.reader(Porelo.class).task(task)));
    }

    @Override
    public void act(Context context) throws Exception {
        final String task = context.value("task");
        context.saveResult(Results.repository(task), task);
        context.saveResult(Results.directories(task), context.result(Results.CHOSEN));
        context.creates(PoreloProject.NEW_CHECKOUT, task);
        context.creates(PoreloProject.REPOSITORY, task);
        context.creates(PoreloProject.TASK, task);
        context.surface(WindowSurface.class).startTask(task);
    }

    @Override
    public Outcome outcome(Context context) {
        final String task = context.value("task");
        return Outcome.temporary("Porelo has the task", () -> context.reader(Porelo.class).task(task).isPresent());
    }
}
