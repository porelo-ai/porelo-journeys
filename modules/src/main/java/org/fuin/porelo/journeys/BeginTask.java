package org.fuin.porelo.journeys;

import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person begins a task in the window. Nothing exists outside the window yet. */
@Step(value = "the person begins a new task on this computer in the project {project} on {surface}",
        surface = WindowSurface.class)
final class BeginTask implements Module {

    @Override
    public Entry entry(Context context) {
        return Entry.require("the window shows the work", () -> context.surface(WindowSurface.class).showsWork());
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(WindowSurface.class).beginTask(context.value("project"));
    }

    @Override
    public Outcome outcome(Context context) {
        return Outcome.temporary("the window prepares a task in the project",
                () -> context.surface(WindowSurface.class).preparesTaskIn(context.value("project")));
    }
}
