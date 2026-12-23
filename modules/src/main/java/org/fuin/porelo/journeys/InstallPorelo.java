package org.fuin.porelo.journeys;

import java.util.List;

import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person installs Porelo together with its adapters. */
@Step(value = "the person installs {packages} on {surface}", surface = InstallationSurface.class)
final class InstallPorelo implements Module {

    /** What a first task with Claude Code in a Maven project needs. */
    private static final List<String> NEEDED = List.of("porelo", "porelo-agent-claude", "porelo-ecosystem-maven");

    /** The package manager skips what an installation that broke halfway has already brought. */
    @Override
    public boolean repeatable() {
        return true;
    }

    @Override
    public Entry entry(Context context) {
        final Pc pc = context.reader(Pc.class);
        return Entry.require("a package that a first task needs is missing", () -> !installed(pc).equals(NEEDED));
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(InstallationSurface.class).install(context.value("packages"));
    }

    @Override
    public Outcome outcome(Context context) {
        final Pc pc = context.reader(Pc.class);
        return Outcome.lasting(Condition.equal("installed packages that a first task needs", NEEDED,
                () -> installed(pc)));
    }

    private static List<String> installed(Pc pc) throws Exception {
        return pc.packages().stream().filter(NEEDED::contains).toList();
    }
}
