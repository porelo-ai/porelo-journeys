package org.fuin.porelo.journeys;

import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** Nobody else works on the server, so the setup may close everything but SSH. */
@Step(value = "the person says that the server is only for their own work on {surface}", surface = WindowSurface.class)
final class UseServerAlone implements Module {

    @Override
    public Entry entry(Context context) {
        return Entry.require("the window asks who works on the server",
                () -> context.surface(WindowSurface.class).machineSetup().shows(MachineSetup.USE));
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(WindowSurface.class).machineSetup().useForOwnWork();
    }

    @Override
    public Outcome outcome(Context context) {
        return Outcome.temporary("the window asks what the server gets",
                () -> context.surface(WindowSurface.class).machineSetup().shows(MachineSetup.PARTS));
    }
}
