package org.fuin.porelo.journeys;

import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** A person starts an agent in a repository they have checked out and sees its console. */
@Step(value = "the person opens the console of task {task} in {repository} on {surface} and accepts the proposed setup",
        surface = TaskSurface.class)
final class OpenConsole implements Module {

    private final StartedTask started;

    OpenConsole(Workstation workstation, Example example) {
        this.started = new StartedTask(workstation, example);
    }

    /** The entry shows that there is no such task, and Porelo refuses a second one with the same name. */
    @Override
    public boolean repeatable() {
        return true;
    }

    @Override
    public Entry entry(Context context) {
        return started.entry(context, "");
    }

    @Override
    public void act(Context context) throws Exception {
        started.register(context);
        context.surface(TaskSurface.class).openConsole(context.value("task"), started.checkout(context));
    }

    @Override
    public Outcome outcome(Context context) {
        return started.outcome(context);
    }
}
