package org.fuin.porelo.journeys;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.fuin.provewalk.surface.cli.Command;
import org.fuin.provewalk.surface.cli.CommandFailedException;
import org.fuin.provewalk.surface.cli.CommandLine;
import org.fuin.provewalk.surface.cli.CommandResult;

/**
 * Reads the person's server over SSH, without the help of Porelo's window. Its address is a secret of the person: nothing
 * that this class returns or throws contains it.
 */
public final class Server {

    /** The user that Porelo's window proposes for the work. */
    static final String WORKER = "agent";

    /** What SSH says when only a key could open the door, and the one of the person does not. */
    static final String ONLY_KEYS = "Permission denied (publickey).";

    private static final String ROOT = "root";

    /** The exit code of ssh itself, if there was no connection. */
    private static final int NO_CONNECTION = 255;

    private static final String UNNAMED = "<the server>";

    private static final ObjectMapper JSON = new ObjectMapper();

    private final CommandLine commandLine = CommandLine.unrecorded();

    private final Workstation workstation;

    private final String ssh;

    /** @param ssh Program {@code ssh}. */
    Server(Workstation workstation, String ssh) {
        this.workstation = workstation;
        this.ssh = ssh;
    }

    /** Whether the person has said where it is. */
    boolean isKnown() {
        return Files.isReadable(workstation.serverAddress());
    }

    /** The address, only for the window. It must not be saved with the run. */
    String address() throws IOException {
        final String address = Files.readString(workstation.serverAddress()).strip();
        if (!address.matches("[A-Za-z0-9][A-Za-z0-9.:-]*")) {
            throw new IOException("The file " + workstation.serverAddress() + " has something else than one address");
        }
        return address;
    }

    /** The distribution and its version, such as {@code ubuntu 26.04}. */
    String system() throws IOException, InterruptedException {
        return read(ROOT, ". /etc/os-release; echo \"$ID $VERSION_ID\"").strip();
    }

    /** What an earlier setup has left there. A new server has nothing of it. */
    List<String> traces() throws IOException, InterruptedException {
        return read(ROOT, packages("${Package}") + "; getent passwd " + WORKER
                + " >/dev/null; case $? in 0) echo " + WORKER + " ;; 2) ;; *) exit 4 ;; esac").lines().toList();
    }

    /**
     * The fingerprint of the key of the server that answers at the address. It shows whether the window tells the truth, not
     * whether somebody stands between: only the provider's console could say that.
     */
    String fingerprint() throws IOException, InterruptedException {
        return read(ROOT, "ssh-keygen -lf /etc/ssh/ssh_host_ed25519_key.pub").split(" ")[1];
    }

    /** Whether root lets in the person with this public key. */
    boolean takes(Path publicKey) throws IOException, InterruptedException {
        final String key = Files.readString(publicKey).split(" ")[1];
        return read(ROOT, "cat ~/.ssh/authorized_keys").lines().anyMatch(line -> line.contains(" " + key));
    }

    /** Which of these packages are installed. */
    Set<String> installed(Set<String> packages) throws IOException, InterruptedException {
        final Set<String> installed = new TreeSet<>();
        read(ROOT, packages("${Package} ${db:Status-Status}")).lines()
                .map(line -> line.split(" ")).filter(parts -> parts[1].equals("installed") && packages.contains(parts[0]))
                .forEach(parts -> installed.add(parts[0]));
        return installed;
    }

    /** Lists Porelo's packages. The exit code 1 says that there is none, and a higher one that the list could not be read. */
    private static String packages(String format) {
        return "dpkg-query -W -f '" + format + "\\n' 'porelo*' 2>/dev/null; [ $? -le 1 ] || exit 3";
    }

    /** The user whom the person's key lets in for the work. */
    String worker() throws IOException, InterruptedException {
        return read(WORKER, "id -un").strip();
    }

    /** Whether somebody is about to type a passphrase for a new vault, and the terminal no longer shows what is typed. */
    boolean waitsForPassphrase() throws IOException, InterruptedException {
        // The brackets keep this command itself out of the list.
        return read(WORKER, "t=$(ps -u " + WORKER + " -o tty=,args= | awk '/[p]orelo vault init/ && $1 ~ /^pts/ {print $1; exit}')"
                + "; if [ -n \"$t\" ] && stty -F \"/dev/$t\" -a | grep -q -- ' -echo '; then echo hidden; fi").strip().equals("hidden");
    }

    /** Whether the vault exists and is open. */
    boolean vaultIsOpen() throws IOException, InterruptedException {
        // The exit code of a shut vault is not zero either.
        return field(read(WORKER, "bash -lc 'porelo vault status --json' || true"), "open").asBoolean();
    }

    /** What Porelo's own check says is missing for running a task. */
    List<String> missing() throws IOException, InterruptedException {
        final List<String> missing = new ArrayList<>();
        // The exit code is not zero if something is missing, and the answer says what.
        for (final JsonNode finding : field(read(WORKER, "bash -lc 'porelo doctor --json' || true"), "findings")) {
            if (field(finding, "state").asText().equals("MISSING")) {
                missing.add(field(finding, "check").asText());
            }
        }
        return missing;
    }

    /** How the server answers somebody who comes as the user for the work without a key. */
    String answerWithoutKey() throws IOException, InterruptedException {
        return refusal(run(WORKER, "true", "-o", "PreferredAuthentications=none"));
    }

    /** How the server answers somebody who wants to be root. It names every way in that is still open. */
    String answerToRoot() throws IOException, InterruptedException {
        return refusal(run(ROOT, "true"));
    }

    private String refusal(CommandResult result) throws IOException {
        if (result.exitCode() == 0) {
            return "welcome";
        }
        final String said = result.err().strip();
        return unnamed(said.substring(said.lastIndexOf(": ") + 1).strip());
    }

    private static JsonNode field(String json, String name) throws IOException {
        return field(JSON.readTree(json), name);
    }

    private static JsonNode field(JsonNode node, String name) throws IOException {
        final JsonNode value = node.get(name);
        if (value == null) {
            throw new IOException("The answer of the server has no field \"" + name + "\"");
        }
        return value;
    }

    private String read(String user, String command) throws IOException, InterruptedException {
        final CommandResult result = run(user, command);
        if (result.exitCode() == NO_CONNECTION) {
            throw new IOException("No connection to the server as " + user + ": " + unnamed(result.err().strip()));
        }
        if (result.exitCode() != 0) {
            throw new IOException("The server could not answer " + user + ". Exit code " + result.exitCode() + ": "
                    + unnamed(result.err().strip()));
        }
        return result.out();
    }

    private CommandResult run(String user, String command, String... options) throws IOException, InterruptedException {
        final Path keys = workstation.serverKeys();
        Workstation.createDirectoryOf(keys);
        // The person's own list of known servers stays untouched, because the window asks only about an unknown one.
        try {
            return commandLine.run(Command.of(ssh).with(options).with("-o", "BatchMode=yes", "-o", "ConnectTimeout=10", "-o", "LogLevel=ERROR",
                    "-o", "GlobalKnownHostsFile=/dev/null", "-o", "UserKnownHostsFile=" + keys,
                    "-o", "StrictHostKeyChecking=accept-new", user + "@" + address(), command));
        } catch (CommandFailedException ex) {
            // Its message has the whole command. The cause would carry it as well, so it is left out.
            throw new IOException(unnamed(String.valueOf(ex.getMessage())));
        }
    }

    private String unnamed(String text) throws IOException {
        return text.replace(address(), UNNAMED);
    }
}
