package org.fuin.porelo.journeys;

import java.util.Map;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person sees which repositories the checkout of a task is made of. */
@Step(value = "the person looks at the subtrees of {task} on {surface}", surface = TaskSurface.class)
final class LookAtSubtrees implements Module {

    private final Workstation workstation;

    LookAtSubtrees(Workstation workstation) {
        this.workstation = workstation;
    }

    /** It only looks. */
    @Override
    public boolean repeatable() {
        return true;
    }

    @Override
    public Entry entry(Context context) {
        return Entry.require("the task runs", () -> context.reader(Porelo.class).task(context.value("task"))
                .filter(Porelo.Task::running).isPresent());
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(TaskSurface.class).showSubtrees(workstation.newCheckout(context.value("task")));
    }

    @Override
    public Outcome outcome(Context context) {
        final String task = context.value("task");
        return Outcome.lasting(Condition.that("every chosen repository has its own directory", () -> {
            final Map<String, String> sources = context.reader(Porelo.class).subtrees(workstation.newCheckout(task));
            return sources.keySet().equals(Results.names(context.result(Results.directories(task))))
                    && sources.entrySet().stream().allMatch(source -> source.getValue().endsWith("/" + source.getKey() + ".git"));
        }));
    }
}
