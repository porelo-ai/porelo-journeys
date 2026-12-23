package org.fuin.porelo.journeys;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import org.fuin.provewalk.surface.cli.Command;
import org.fuin.provewalk.surface.cli.CommandLine;

/** Installs Porelo on the command line. */
final class CliInstallation implements InstallationSurface {

    /** About a hundred megabytes are downloaded. The rest is for a slow connection. */
    private static final Duration LIMIT = Duration.ofMinutes(10);

    private final CommandLine commandLine;

    private final Workstation workstation;

    private final Installer installer;

    CliInstallation(CommandLine commandLine, Workstation workstation, Installer installer) {
        this.commandLine = commandLine;
        this.workstation = workstation;
        this.installer = installer;
    }

    @Override
    public void addPackageSource() throws Exception {
        for (final String line : installer.source()) {
            commandLine.run(Command.shell(line).within(LIMIT)).orThrow();
        }
    }

    @Override
    public void install(String packages) throws Exception {
        // Quoted, so that the shell does not look for files with such names.
        commandLine.run(Command.shell(installer.install() + " '" + packages + "'").within(LIMIT)
                .answering("[Y/n]", "y")).orThrow();
    }

    @Override
    public void setUp(Path passphrase) throws Exception {
        final String secret = Files.readString(passphrase).strip();
        commandLine.run(porelo("setup").within(LIMIT)
                .answeringSecretly("New vault passphrase:", secret)
                .answeringSecretly("New vault passphrase again:", secret)).orThrow();
    }

    @Override
    public void check() throws Exception {
        commandLine.run(porelo("doctor").within(LIMIT)).orThrow();
    }

    @Override
    public void takeSignInOver(String agent) throws Exception {
        commandLine.run(porelo("vault", "import", agent)).orThrow();
    }

    private Command porelo(String... arguments) {
        final String[] words = new String[arguments.length + 1];
        words[0] = workstation.porelo();
        System.arraycopy(arguments, 0, words, 1, arguments.length);
        return Command.of(words);
    }
}
