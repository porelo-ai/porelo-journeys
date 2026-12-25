package org.fuin.porelo.journeys;

import java.nio.file.Path;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person looks at what Porelo has found out about their project. */
@Step(value = "the person looks at the setup of {repository} on {surface}", surface = TaskSurface.class)
final class LookAtSetup implements Module {

    private final Workstation workstation;

    private final Example example;

    LookAtSetup(Workstation workstation, Example example) {
        this.workstation = workstation;
        this.example = example;
    }

    /** It only looks. */
    @Override
    public boolean repeatable() {
        return true;
    }

    @Override
    public Entry entry(Context context) {
        return Entry.require("the checkout has a setup", () -> context.reader(Setup.class).exists(checkout(context)));
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(TaskSurface.class).showSetup(checkout(context));
    }

    @Override
    public Outcome outcome(Context context) {
        final Setup setup = context.reader(Setup.class);
        final Path checkout = checkout(context);
        return Outcome.lasting("the setup installs JDK " + example.java(),
                        () -> setup.installsJdk(checkout, example.java()))
                .and(Outcome.lasting(Condition.equal("hosts that the setup allows", example.hosts(),
                        () -> setup.hosts(checkout))));
    }

    private Path checkout(Context context) {
        return workstation.checkout(context.value("repository"));
    }
}
