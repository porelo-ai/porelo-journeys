package org.fuin.porelo.journeys;

import java.util.List;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person goes on only if the window shows the key that the server names on its own console. */
@Step(value = "the person compares the key of the server and calls it {machine} on {surface}", surface = WindowSurface.class)
final class CompareKey implements Module {

    @Override
    public Entry entry(Context context) {
        final String machine = context.value("machine");
        return Entry.require("the window looks at the machine",
                        () -> context.surface(WindowSurface.class).machineSetup().shows(MachineSetup.MACHINE))
                .and(Condition.that("the window does not know the machine",
                        () -> !context.surface(WindowSurface.class).machineSetup().machines().contains(machine)));
    }

    @Override
    public void act(Context context) throws Exception {
        final MachineSetup setup = context.surface(WindowSurface.class).machineSetup();
        if (!List.of(setup.key().split("\\s+")).contains(context.reader(Server.class).fingerprint())) {
            throw new IllegalStateException("The window shows another key than the server has, so the person does not trust it");
        }
        context.creates(PoreloProject.MACHINE, context.value("machine"));
        setup.trust(context.value("machine"));
    }

    @Override
    public Outcome outcome(Context context) {
        return Outcome.temporary("the window asks who works on the server",
                        () -> context.surface(WindowSurface.class).machineSetup().shows(MachineSetup.USE))
                .and(Outcome.temporary(Condition.equal("what Porelo has left on the server", List.of(),
                        () -> context.reader(Server.class).traces())));
    }
}
