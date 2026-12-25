package org.fuin.porelo.journeys;

import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person sees on which machines work can run, and that there can be more than this PC. */
@Step(value = "the person looks at their machines on {surface}", surface = WindowSurface.class)
final class LookAtMachines implements Module {

    @Override
    public Entry entry(Context context) {
        return Entry.none();
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(WindowSurface.class).showMachines();
    }

    @Override
    public Outcome outcome(Context context) {
        return Outcome.temporary("the window offers to add a machine",
                () -> context.surface(WindowSurface.class).offersAnotherMachine());
    }
}
