package org.fuin.porelo.journeys;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person chooses what the server gets, reads the commands, and runs them as root. */
@Step(value = "the person installs {agent} and {homeserver} on the server on {surface}", surface = WindowSurface.class)
final class InstallOnServer implements Module {

    @Override
    public Entry entry(Context context) {
        return Entry.require("the window can prepare the server",
                        () -> context.surface(WindowSurface.class).machineSetup().shows(MachineSetup.PREPARE))
                .and(Condition.equal("what Porelo has left on the server", List.of(), () -> context.reader(Server.class).traces()));
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(WindowSurface.class).machineSetup()
                .install(List.of(context.value("agent"), context.value("homeserver")));
    }

    @Override
    public Outcome outcome(Context context) {
        final Set<String> packages = new TreeSet<>(Set.of("porelo", context.value("agent"), context.value("homeserver")));
        return Outcome.temporary(Condition.equal("packages on the server", packages,
                () -> context.reader(Server.class).installed(packages)));
    }
}
