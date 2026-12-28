package org.fuin.porelo.journeys;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import org.fuin.provewalk.surface.cli.Command;
import org.fuin.provewalk.surface.cli.CommandFailedException;
import org.fuin.provewalk.surface.cli.CommandLine;

/**
 * The servers whose keys the person has accepted. No message names an address, since it could be saved with the run.
 *
 * @param directory The directory {@code .ssh}.
 */
record KnownServers(Path directory) {

    /** Whether the person's SSH knows a key of the server at this address. */
    boolean has(String address) throws IOException, InterruptedException {
        // ssh-keygen also finds an address that is only saved as a hash. It ends with 1 if there is none.
        final int found = Files.exists(file()) ? keygen("-F", address, "-f", file().toString()) : 1;
        if (found > 1) {
            throw new IOException("ssh-keygen could not read " + file());
        }
        return found == 0;
    }

    /** Works on a copy, because ssh-keygen replaces the person's own backup of the file. */
    void forget(String address) throws IOException, InterruptedException {
        if (!has(address)) {
            return;
        }
        final Path copy = Files.createTempFile("known-hosts", "");
        try {
            Files.copy(file(), copy, StandardCopyOption.REPLACE_EXISTING);
            if (keygen("-R", address, "-f", copy.toString()) != 0) {
                throw new IOException("ssh-keygen could not take the server out of " + file());
            }
            Files.write(file(), Files.readAllBytes(copy));
        } finally {
            Files.deleteIfExists(copy);
            Files.deleteIfExists(copy.resolveSibling(copy.getFileName() + ".old"));
        }
    }

    private Path file() {
        return directory.resolve("known_hosts");
    }

    private static int keygen(String... arguments) throws IOException, InterruptedException {
        try {
            return CommandLine.unrecorded().run(Command.of("ssh-keygen").with(arguments)).exitCode();
        } catch (CommandFailedException ex) {
            // Its message has the whole command.
            throw new IOException("ssh-keygen could not be used");
        }
    }
}
