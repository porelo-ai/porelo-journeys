package org.fuin.porelo.journeys;

import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person shows who they are. The private key stays in their SSH agent. */
@Step(value = "the person identifies themselves with their SSH key on {surface}", surface = WindowSurface.class)
final class Identify implements Module {

    @Override
    public Entry entry(Context context) {
        return Entry.require("the window asks who the person is",
                () -> context.surface(WindowSurface.class).machineSetup().shows(MachineSetup.IDENTITY));
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(WindowSurface.class).machineSetup().identify();
    }

    @Override
    public Outcome outcome(Context context) {
        return Outcome.temporary("the window asks for the address",
                () -> context.surface(WindowSurface.class).machineSetup().shows(MachineSetup.ADDRESS));
    }
}
