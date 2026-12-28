package org.fuin.porelo.journeys;

import java.util.List;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The server stands beside the PC in the window, and Porelo there says that nothing is missing. */
@Step(value = "the person sees on {surface} that {machine} is ready for work", surface = WindowSurface.class)
final class ServerIsReady implements Module {

    @Override
    public Entry entry(Context context) {
        return Entry.require("the window can end the setup",
                () -> context.surface(WindowSurface.class).machineSetup().shows(MachineSetup.LOCK));
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(WindowSurface.class).machineSetup().finish(context.value("machine"));
    }

    @Override
    public Outcome outcome(Context context) {
        return Outcome.temporary("the window lists the machine",
                        () -> context.surface(WindowSurface.class).machineSetup().machines().contains(context.value("machine")))
                .and(Outcome.lasting(Condition.equal("missing on the server", List.of(),
                        () -> context.reader(Server.class).missing())));
    }
}
