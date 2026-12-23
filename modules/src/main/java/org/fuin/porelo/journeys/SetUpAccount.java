package org.fuin.porelo.journeys;

import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person prepares their account once. This starts the daemon and creates the vault. */
@Step(value = "the person sets up the account on {surface}", surface = InstallationSurface.class)
final class SetUpAccount implements Module {

    private final Workstation workstation;

    SetUpAccount(Workstation workstation) {
        this.workstation = workstation;
    }

    @Override
    public Entry entry(Context context) {
        return Entry.require("this account has never used Porelo", () -> !context.reader(Pc.class).usedPorelo());
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(InstallationSurface.class).setUp(workstation.passphrase());
    }

    @Override
    public Outcome outcome(Context context) {
        final Porelo porelo = context.reader(Porelo.class);
        return Outcome.lasting("the daemon answers", porelo::daemonAnswers)
                .and(Outcome.lasting("the vault is open", porelo::vaultIsOpen));
    }
}
