package org.fuin.porelo.journeys;

import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** A person gives an agent a request that it finishes on its own. The repository already has its setup. */
@Step(value = "the person starts the unattended task {task} in {repository} on {surface} with the request {request}",
        surface = TaskSurface.class)
final class StartUnattended implements Module {

    private final StartedTask started;

    StartUnattended(Workstation workstation, Example example) {
        this.started = new StartedTask(workstation, example);
    }

    /** The entry shows that there is no such task, and Porelo refuses a second one with the same name. */
    @Override
    public boolean repeatable() {
        return true;
    }

    @Override
    public Entry entry(Context context) {
        return started.entry(context, "?? " + StartedTask.SETUP);
    }

    @Override
    public void act(Context context) throws Exception {
        started.register(context);
        context.surface(TaskSurface.class).startUnattended(
                context.value("task"), started.checkout(context), context.value("request"));
    }

    @Override
    public Outcome outcome(Context context) {
        return started.outcome(context);
    }
}
