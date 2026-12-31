package org.fuin.porelo.journeys;

import java.util.List;
import java.util.Optional;

import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/**
 * The person lets Porelo use the API key that their agent already has. The agent on the PC keeps it. A subscription is not
 * taken over.
 */
@Step(value = "the person takes the sign-in of {agent} into the vault on {surface}", surface = InstallationSurface.class)
final class TakeSignInOver implements Module {

    @Override
    public Entry entry(Context context) {
        final Porelo porelo = context.reader(Porelo.class);
        return Entry.require("the vault is open", porelo::vaultIsOpen)
                .and(Condition.that("the vault holds no sign-in for the agent",
                        () -> !porelo.agentIsSignedIn(context.value("agent"))));
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(InstallationSurface.class).takeSignInOver(context.value("agent"));
    }

    @Override
    public Outcome outcome(Context context) {
        final Optional<SignIn> signIn = SignIn.of(context.result(Results.SIGN_IN));
        return Outcome.lasting("the vault holds the sign-in of the agent",
                        () -> context.reader(Porelo.class).agentIsSignedIn(context.value("agent")))
                .and(Outcome.lasting(Condition.equal("kinds of sign-in for Claude in the vault",
                        List.of(signIn.orElseThrow().vaultType()),
                        () -> context.reader(Porelo.class).storedTypes("anthropic"))))
                .and(Outcome.lasting(Condition.equal("sign-in of Claude Code", signIn,
                        context.reader(Pc.class)::claudeSignIn)));
    }
}
