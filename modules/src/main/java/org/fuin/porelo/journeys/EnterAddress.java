package org.fuin.porelo.journeys;

import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person logs in at the server, but only after they have compared its key with what the server itself says. */
@Step(value = "the person enters the address of the server and compares its key on {surface}", surface = WindowSurface.class)
final class EnterAddress implements Module {

    @Override
    public Entry entry(Context context) {
        return Entry.require("the window asks for the address",
                () -> context.surface(WindowSurface.class).machineSetup().shows(MachineSetup.ADDRESS));
    }

    @Override
    public void act(Context context) throws Exception {
        final Server server = context.reader(Server.class);
        final MachineSetup setup = context.surface(WindowSurface.class).machineSetup();
        if (!setup.askForKey(server.address()).contains(server.fingerprint())) {
            throw new IllegalStateException("The window shows another key than the server has, so the person does not trust it");
        }
        setup.trust();
    }

    @Override
    public Outcome outcome(Context context) {
        return Outcome.temporary("the window can prepare the server",
                () -> context.surface(WindowSurface.class).machineSetup().shows(MachineSetup.PREPARE));
    }
}
