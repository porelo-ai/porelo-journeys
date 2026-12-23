package org.fuin.porelo.journeys;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;

import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.ModuleKind;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** Checks that the PC is as it is before Porelo, and chooses the passphrase that the person will use. */
@Step("a PC on which Claude Code is signed in with {signIn} and Porelo is not installed")
final class PcWithoutPorelo implements Module {

    private final Workstation workstation;

    PcWithoutPorelo(Workstation workstation) {
        this.workstation = workstation;
    }

    @Override
    public ModuleKind kind() {
        return ModuleKind.ENVIRONMENT;
    }

    @Override
    public boolean repeatable() {
        return true;
    }

    @Override
    public Entry entry(Context context) {
        return Entry.require("the journey names a kind of sign-in that exists",
                () -> SignIn.of(context.value("signIn")).isPresent());
    }

    @Override
    public void act(Context context) throws Exception {
        context.saveResult(Results.SIGN_IN, context.value("signIn"));
        final Path file = workstation.passphrase();
        if (Files.notExists(file)) {
            write(file);
        }
    }

    @Override
    public Outcome outcome(Context context) {
        final Pc pc = context.reader(Pc.class);
        return Outcome.lasting(Condition.equal("sign-in of Claude Code",
                        SignIn.of(context.value("signIn")), pc::claudeSignIn))
                .and(Outcome.temporary(Condition.equal("installed packages of Porelo", List.of(), pc::packages)))
                .and(Outcome.temporary("this account has never used Porelo", () -> !pc.usedPorelo()));
    }

    /** The vault protects only test data, but its passphrase is still nobody else's business. */
    private static void write(Path file) throws IOException {
        final byte[] random = new byte[12];
        new SecureRandom().nextBytes(random);
        Files.createDirectories(file.resolve(".."));
        Files.createFile(file, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        Files.writeString(file, HexFormat.of().formatHex(random));
    }
}
