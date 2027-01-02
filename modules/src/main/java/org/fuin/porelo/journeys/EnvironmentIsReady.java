package org.fuin.porelo.journeys;

import java.util.List;
import java.util.UUID;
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
        final SimulatedModel model = context.reader(SimulatedModel.class);
        return Entry.require("no simulated model of an earlier run is left, which \"provewalk clean\" removes", model::isGone)
                // What is there could not be put back, and a real key must not be in reach of a run with the simulated model.
                .and(Condition.equal("credentials in the vault that the simulated model would replace", List.of(),
                        () -> model.isChosen() ? context.reader(Porelo.class).credentials() : List.of()));
    }

    @Override
    public void act(Context context) throws Exception {
        final SimulatedModel model = context.reader(SimulatedModel.class);
        context.saveResult(Results.MODEL, model.isChosen() ? Results.SIMULATED : Results.REAL);
        if (model.isChosen()) {
            final String owner = UUID.randomUUID().toString();
            context.creates(PoreloProject.SIMULATED_MODEL, owner);
            model.start(owner);
        }
        context.saveResult("porelo.version", context.reader(Porelo.class).version());
    }

    @Override
    public Outcome outcome(Context context) {
        final Porelo porelo = context.reader(Porelo.class);
        final Gate gate = context.reader(Gate.class);
        final Outcome ready = Outcome.lasting("the daemon answers", porelo::daemonAnswers)
                .and(Outcome.lasting("the vault is open", porelo::vaultIsOpen))
                .and(Outcome.lasting("agent \"" + AGENT + "\" is installed and signed in",
                        () -> porelo.agentIsSignedIn(AGENT)))
                .and(Outcome.lasting("Porelo recognizes Maven projects", () -> porelo.recognizes("maven")))
                .and(Outcome.temporary(Condition.equal("tasks of this account", List.of(), porelo::tasks)))
                .and(Outcome.temporary(
                        Condition.equal("repositories in default", List.of(), porelo::repositories)))
                .and(Outcome.temporary(Condition.equal("mirrors at the gate", List.of(), gate::mirrors)));
        final SimulatedModel model = context.reader(SimulatedModel.class);
        return model.isChosen() ? ready.and(Outcome.lasting("the simulated model answers", model::answers))
                .and(Outcome.lasting(Condition.equal("credentials in the vault", List.of(SimulatedModel.CREDENTIAL),
                        porelo::credentials)))
                // A run that began with the simulated model is never resumed with a real one.
                : ready.and(Outcome.lasting("no simulated model is in use", model::isGone));
    }
}
