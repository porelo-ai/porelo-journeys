package org.fuin.porelo.journeys;

import java.nio.file.Files;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.ModuleKind;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person has made a pair of keys, and has given the public one to the provider when they rented the server. */
@Step("the public part of the person's SSH key {key} is on the server")
final class KeyIsOnServer implements Module {

    private final Workstation workstation;

    KeyIsOnServer(Workstation workstation) {
        this.workstation = workstation;
    }

    @Override
    public ModuleKind kind() {
        return ModuleKind.ENVIRONMENT;
    }

    @Override
    public Entry entry(Context context) {
        final String key = context.value("key");
        return Entry.require("the private key " + key, () -> Files.isRegularFile(workstation.ssh().resolve(key)))
                .and(Condition.that("the public key " + key + ".pub",
                        () -> Files.isRegularFile(workstation.ssh().resolve(key + ".pub"))));
    }

    @Override
    public void act(Context context) {
        // The provider has put it there.
    }

    @Override
    public Outcome outcome(Context context) {
        return Outcome.temporary("root on the server takes the key " + context.value("key"),
                () -> context.reader(Server.class).takes(workstation.ssh().resolve(context.value("key") + ".pub")));
    }
}
