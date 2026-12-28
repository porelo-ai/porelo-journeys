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

/** The person runs the setup as root, as they have read it. */
@Step(value = "the person installs {agent} and {homeserver} on the server on {surface}", surface = WindowSurface.class)
final class InstallOnServer implements Module {

    @Override
    public Entry entry(Context context) {
        return Entry.require("the window can run the setup",
                        () -> context.surface(WindowSurface.class).machineSetup().canInstall())
                .and(Condition.equal("what Porelo has left on the server", List.of(), () -> context.reader(Server.class).traces()));
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(WindowSurface.class).machineSetup().install();
    }

    @Override
    public Outcome outcome(Context context) {
        final Set<String> packages = new TreeSet<>(Set.of("porelo", context.value("agent"), context.value("homeserver")));
        return Outcome.temporary(Condition.equal("packages on the server", packages,
                () -> context.reader(Server.class).installed(packages)));
    }
}
