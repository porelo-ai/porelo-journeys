package org.fuin.porelo.journeys;

import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** A person leaves the agent's console, and the task goes on. */
@Step(value = "the person leaves the console of {task} on {surface}", surface = TaskSurface.class)
final class LeaveConsole implements Module {

    @Override
    public Entry entry(Context context) {
        return Entry.require("the task is running", () -> running(context));
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(TaskSurface.class).leaveConsole(context.value("task"));
    }

    @Override
    public Outcome outcome(Context context) {
        return Outcome.temporary("the task is still running", () -> running(context));
    }

    private static boolean running(Context context) throws Exception {
        return context.reader(Porelo.class).task(context.value("task")).filter(Porelo.Task::running).isPresent();
    }
}
