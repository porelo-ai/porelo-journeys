package org.fuin.porelo.journeys;

import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person adds their server by its address, and says that they log in as root, as the provider has set it up. */
@Step(value = "the person enters the address of the server on {surface}", surface = WindowSurface.class)
final class EnterAddress implements Module {

    private final Workstation workstation;

    EnterAddress(Workstation workstation) {
        this.workstation = workstation;
    }

    @Override
    public Entry entry(Context context) {
        return Entry.require("the window shows the work", () -> context.surface(WindowSurface.class).showsWork())
                // The window asks for the key only then.
                .and(Condition.that("SSH does not know the server",
                        () -> !new KnownServers(workstation.ssh()).has(context.reader(Server.class).address())))
                // The window would offer to go on with it.
                .and(Condition.that("the window has no unfinished setup of the server",
                        () -> !new WindowSettings(workstation.windowSettings())
                                .hasEntered(context.reader(Server.class).address())));
    }

    @Override
    public void act(Context context) throws Exception {
        final WindowSurface window = context.surface(WindowSurface.class);
        window.showMachines();
        context.creates(PoreloProject.SERVER, "server");
        window.machineSetup().begin(context.reader(Server.class).address(), Server.ROOT);
    }

    @Override
    public Outcome outcome(Context context) {
        return Outcome.temporary("the window looks at the machine",
                () -> context.surface(WindowSurface.class).machineSetup().shows(MachineSetup.MACHINE));
    }
}
