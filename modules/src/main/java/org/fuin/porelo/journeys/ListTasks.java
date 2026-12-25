package org.fuin.porelo.journeys;

import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person sees all tasks of this PC, wherever they were started. */
@Step(value = "the person lists the tasks on {surface}", surface = TaskSurface.class)
final class ListTasks implements Module {

    /** It only looks. */
    @Override
    public boolean repeatable() {
        return true;
    }

    @Override
    public Entry entry(Context context) {
        return Entry.require("there is a task", () -> !context.reader(Porelo.class).tasks().isEmpty());
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(TaskSurface.class).listTasks();
    }

    @Override
    public Outcome outcome(Context context) {
        return Outcome.temporary("there is still a task", () -> !context.reader(Porelo.class).tasks().isEmpty());
    }
}
