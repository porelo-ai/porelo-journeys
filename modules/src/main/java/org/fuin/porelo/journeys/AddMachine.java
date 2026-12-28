package org.fuin.porelo.journeys;

import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person adds their server in the window, by a name of their own. */
@Step(value = "the person adds the new machine {machine} on {surface}", surface = WindowSurface.class)
final class AddMachine implements Module {

    private final Workstation workstation;

    AddMachine(Workstation workstation) {
        this.workstation = workstation;
    }

    @Override
    public Entry entry(Context context) {
        final String machine = context.value("machine");
        return Entry.require("the window shows the work", () -> context.surface(WindowSurface.class).showsWork())
                .and(Condition.that("the window does not know the machine",
                        () -> !context.surface(WindowSurface.class).machineSetup().machines().contains(machine)))
        // Cleaning up removes this host, so it must be the journey's own.
        .and(Condition.that("SSH does not know the machine",
                () -> !new SshHosts(workstation.ssh()).has(SshHosts.name(machine))));
    }

    @Override
    public void act(Context context) throws Exception {
        context.creates(PoreloProject.MACHINE, context.value("machine"));
        context.surface(WindowSurface.class).showMachines();
        context.surface(WindowSurface.class).machineSetup().begin(context.value("machine"));
    }

    @Override
    public Outcome outcome(Context context) {
        return Outcome.temporary("the window asks who the person is",
                () -> context.surface(WindowSurface.class).machineSetup().shows(MachineSetup.IDENTITY));
    }
}
