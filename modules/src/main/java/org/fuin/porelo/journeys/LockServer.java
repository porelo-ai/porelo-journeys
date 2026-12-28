package org.fuin.porelo.journeys;

import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person needs neither root nor a password any more. From now on only their key opens the server. */
@Step(value = "the person closes the way in for root and passwords on {surface}", surface = WindowSurface.class)
final class LockServer implements Module {

    @Override
    public Entry entry(Context context) {
        return Entry.require("the window offers a drive",
                () -> context.surface(WindowSurface.class).machineSetup().shows(MachineSetup.DRIVE));
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(WindowSurface.class).machineSetup().lock();
    }

    @Override
    public Outcome outcome(Context context) {
        return Outcome.lasting(Condition.equal("answer to somebody who wants to be root", Server.ONLY_KEYS,
                        () -> context.reader(Server.class).answerToRoot()))
                .and(Outcome.lasting(Condition.equal("answer to somebody without a key", Server.ONLY_KEYS,
                        () -> context.reader(Server.class).answerWithoutKey())))
                .and(Outcome.lasting(Condition.equal("user for the work", Server.WORKER,
                        () -> context.reader(Server.class).worker())));
    }
}
