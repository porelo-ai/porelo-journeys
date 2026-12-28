package org.fuin.porelo.journeys;

import java.util.List;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person reads what the setup would do. Nothing of it is done yet. */
@Step(value = "the person reads what the setup would do to the server on {surface}", surface = WindowSurface.class)
final class ReadServerSetup implements Module {

    @Override
    public Entry entry(Context context) {
        return Entry.require("the window shows everything once more",
                () -> context.surface(WindowSurface.class).machineSetup().shows(MachineSetup.REVIEW));
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(WindowSurface.class).machineSetup().preview();
    }

    @Override
    public Outcome outcome(Context context) {
        return Outcome.temporary("the window can run the setup",
                        () -> context.surface(WindowSurface.class).machineSetup().canInstall())
                .and(Outcome.temporary(Condition.equal("what Porelo has left on the server", List.of(),
                        () -> context.reader(Server.class).traces())));
    }
}
