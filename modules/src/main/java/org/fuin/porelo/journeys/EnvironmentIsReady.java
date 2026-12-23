package org.fuin.porelo.journeys;

import java.util.List;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.ModuleKind;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** Checks that the account can run a journey and that nothing is left over from an earlier one. */
@Step("the environment is ready")
final class EnvironmentIsReady implements Module {

    static final String AGENT = "claude";

    @Override
    public ModuleKind kind() {
        return ModuleKind.ENVIRONMENT;
    }

    /** It only reads. */
    @Override
    public boolean repeatable() {
        return true;
    }

    @Override
    public Entry entry(Context context) {
        return Entry.none();
    }

    @Override
    public void act(Context context) throws Exception {
        context.saveResult("porelo.version", context.reader(Porelo.class).version());
    }

    @Override
    public Outcome outcome(Context context) {
        final Porelo porelo = context.reader(Porelo.class);
        final Gate gate = context.reader(Gate.class);
        return Outcome.lasting("the daemon answers", porelo::daemonAnswers)
                .and(Outcome.lasting("the vault is open", porelo::vaultIsOpen))
                .and(Outcome.lasting("agent \"" + AGENT + "\" is installed and signed in",
                        () -> porelo.agentIsSignedIn(AGENT)))
                .and(Outcome.lasting("Porelo recognizes Maven projects", () -> porelo.recognizes("maven")))
                .and(Outcome.temporary(Condition.equal("tasks of this account", List.of(), porelo::tasks)))
                .and(Outcome.temporary(
                        Condition.equal("repositories in default", List.of(), porelo::repositories)))
                .and(Outcome.temporary(Condition.equal("mirrors at the gate", List.of(), gate::mirrors)));
    }
}
