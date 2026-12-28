package org.fuin.porelo.journeys;

import java.security.SecureRandom;
import java.time.Duration;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person chooses a passphrase. The one of a run is made here and kept nowhere, since the server is used only once. */
@Step(value = "the person creates the vault of {machine} on {surface}", surface = WindowSurface.class)
final class CreateServerVault implements Module {

    private static final String LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";

    private static final int LENGTH = 24;

    private static final long LOOK_AGAIN_MILLIS = 500;

    private final WindowProgram window;

    CreateServerVault(WindowProgram window) {
        this.window = window;
    }

    @Override
    public Entry entry(Context context) {
        return Entry.require("the window asks for the passphrase of a vault",
                () -> context.surface(WindowSurface.class).machineSetup().asksForPassphrase());
    }

    @Override
    public void act(Context context) throws Exception {
        final MachineSetup setup = context.surface(WindowSurface.class).machineSetup();
        final Server server = context.reader(Server.class);
        final String passphrase = passphrase();
        // Typed too early, the terminal would show it.
        awaitQuestion(server);
        setup.enterPassphrase(passphrase);
        awaitQuestion(server);
        setup.enterPassphrase(passphrase);
        setup.awaitReady();
    }

    @Override
    public Outcome outcome(Context context) {
        return Outcome.temporary("the vault on the server is open", () -> context.reader(Server.class).vaultIsOpen())
                .and(Outcome.temporary("the window calls the server ready",
                        () -> context.surface(WindowSurface.class).machineSetup().isReady()));
    }

    /** The question came after 2 s. */
    private void awaitQuestion(Server server) throws Exception {
        final Duration limit = window.limit();
        final long end = System.nanoTime() + limit.toNanos();
        while (!server.waitsForPassphrase()) {
            if (System.nanoTime() > end) {
                throw new IllegalStateException("The terminal did not ask for a passphrase within " + limit.toSeconds() + " s");
            }
            Thread.sleep(LOOK_AGAIN_MILLIS);
        }
    }

    private static String passphrase() {
        final StringBuilder passphrase = new StringBuilder();
        new SecureRandom().ints(LENGTH, 0, LETTERS.length()).forEach(index -> passphrase.append(LETTERS.charAt(index)));
        return passphrase.toString();
    }
}
