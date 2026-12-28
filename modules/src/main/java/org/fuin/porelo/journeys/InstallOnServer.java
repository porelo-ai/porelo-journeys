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
        final Server server = context.reader(Server.class);
        return Outcome.temporary(Condition.equal("packages on the server", packages, () -> server.installed(packages)))
                .and(Outcome.temporary(Condition.equal("user for the work", Server.WORKER, server::worker)))
                // The setup itself closes everything but SSH, and there only a key opens.
                .and(Outcome.lasting(Condition.equal("answer to root without a key", Server.ONLY_KEYS,
                        () -> server.answerWithoutKey(Server.ROOT))))
                .and(Outcome.temporary(Condition.equal("answer to the user for the work without a key", Server.ONLY_KEYS,
                        () -> server.answerWithoutKey(Server.WORKER))))
                .and(Outcome.lasting(Condition.equal("ways past the firewall", List.of(), server::openings)))
                .and(Outcome.temporary("the window asks for the passphrase of a vault",
                        () -> context.surface(WindowSurface.class).machineSetup().asksForPassphrase()));
    }
}
