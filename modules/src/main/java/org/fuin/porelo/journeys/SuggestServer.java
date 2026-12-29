package org.fuin.porelo.journeys;

import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person does not know how big a server must be. The window asks about the work and suggests one. */
@Step(value = "the person lets the window suggest a size for a server on {surface}", surface = WindowSurface.class)
final class SuggestServer implements Module {

    /** It only looks. */
    @Override
    public boolean repeatable() {
        return true;
    }

    @Override
    public Entry entry(Context context) {
        return Entry.require("the window shows the work", () -> context.surface(WindowSurface.class).showsWork());
    }

    @Override
    public void act(Context context) throws Exception {
        final WindowSurface window = context.surface(WindowSurface.class);
        window.showMachines();
        window.suggestServer();
    }

    @Override
    public Outcome outcome(Context context) {
        return Outcome.temporary("the window offers to add a machine",
                () -> context.surface(WindowSurface.class).offersAnotherMachine());
    }
}
