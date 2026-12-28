package org.fuin.porelo.journeys;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person chooses what the server gets besides Porelo itself. */
@Step(value = "the person chooses {agent} and {part} for the server on {surface}", surface = WindowSurface.class)
final class ChooseForServer implements Module {

    @Override
    public Entry entry(Context context) {
        return Entry.require("the window asks what the server gets",
                () -> context.surface(WindowSurface.class).machineSetup().shows(MachineSetup.PARTS));
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(WindowSurface.class).machineSetup().choose(context.value("agent"), context.value("part"));
    }

    @Override
    public Outcome outcome(Context context) {
        final Set<String> chosen = new TreeSet<>(MachineSetup.ALWAYS);
        chosen.add(context.value("agent"));
        // The window names a part differently in its summary: "Chat" is "the chat" there.
        chosen.add("the " + context.value("part").toLowerCase(Locale.ROOT));
        return Outcome.temporary(Condition.equal("what the window would install", chosen,
                        () -> context.surface(WindowSurface.class).machineSetup().chosen()))
                .and(Outcome.temporary(Condition.equal("what Porelo has left on the server", List.of(),
                        () -> context.reader(Server.class).traces())));
    }
}
