package org.fuin.porelo.journeys;

import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** A person watches what an unattended agent does. */
@Step(value = "the person follows the log of {task} on {surface} until the agent has finished",
        surface = TaskSurface.class)
final class FollowLog implements Module {

    /** It only reads. */
    @Override
    public boolean repeatable() {
        return true;
    }

    @Override
    public Entry entry(Context context) {
        return Entry.none();
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(TaskSurface.class).followLog(context.value("task"), () -> finished(context));
    }

    @Override
    public Outcome outcome(Context context) {
        return Outcome.temporary("the agent has finished", () -> finished(context));
    }

    private static boolean finished(Context context) throws Exception {
        return context.reader(Porelo.class).agentHasFinished(context.value("task"));
    }
}
