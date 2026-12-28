package org.fuin.porelo.journeys;

import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person reaches the server as the user that is only for the work. */
@Step(value = "the person connects to {machine} on {surface}", surface = WindowSurface.class)
final class ConnectToServer implements Module {

    private final Workstation workstation;

    ConnectToServer(Workstation workstation) {
        this.workstation = workstation;
    }

    @Override
    public Entry entry(Context context) {
        return Entry.require("the window can connect",
                () -> context.surface(WindowSurface.class).machineSetup().shows(MachineSetup.CONNECT));
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(WindowSurface.class).machineSetup().connect();
    }

    @Override
    public Outcome outcome(Context context) {
        final String host = SshHosts.name(context.value("machine"));
        return Outcome.lasting(Condition.equal("user for the work", Server.WORKER, () -> context.reader(Server.class).worker()))
                .and(Outcome.lasting(Condition.equal("user in the settings of SSH", Server.WORKER,
                        () -> new SshHosts(workstation.ssh()).user(host).orElse(""))));
    }
}
