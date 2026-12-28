package org.fuin.porelo.journeys;

import java.util.List;
import java.util.Set;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person lets the window ask the server what it can get, and chooses. */
@Step(value = "the person chooses {agent} and {homeserver} for the server on {surface}", surface = WindowSurface.class)
final class ChooseForServer implements Module {

    @Override
    public Entry entry(Context context) {
        return Entry.require("the window can prepare the server",
                        () -> context.surface(WindowSurface.class).machineSetup().shows(MachineSetup.PREPARE))
                .and(Condition.equal("what Porelo has left on the server", List.of(), () -> context.reader(Server.class).traces()));
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(WindowSurface.class).machineSetup()
                .choose(List.of(context.value("agent"), context.value("homeserver")));
    }

    @Override
    public Outcome outcome(Context context) {
        return Outcome.temporary(Condition.equal("chosen packages", Set.of(context.value("agent"), context.value("homeserver")),
                        () -> context.surface(WindowSurface.class).machineSetup().chosen()))
                .and(Outcome.temporary(Condition.equal("what Porelo has left on the server", List.of(),
                        () -> context.reader(Server.class).traces())));
    }
}
