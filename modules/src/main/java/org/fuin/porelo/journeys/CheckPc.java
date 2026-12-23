package org.fuin.porelo.journeys;

import java.util.List;

import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person lets Porelo check whether anything is missing on their PC. */
@Step(value = "the person checks the PC on {surface}", surface = InstallationSurface.class)
final class CheckPc implements Module {

    /** It only reads. */
    @Override
    public boolean repeatable() {
        return true;
    }

    @Override
    public Entry entry(Context context) {
        return Entry.require("the daemon answers", context.reader(Porelo.class)::daemonAnswers);
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(InstallationSurface.class).check();
    }

    @Override
    public Outcome outcome(Context context) {
        return Outcome.lasting(Condition.equal("what a task needs and this PC does not have", List.of(),
                context.reader(Porelo.class)::missing));
    }
}
