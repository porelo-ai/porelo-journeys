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
import java.util.regex.Pattern;
import org.fuin.provewalk.surface.cli.Command;
import org.fuin.provewalk.surface.cli.CommandFailedException;
import org.fuin.provewalk.surface.cli.CommandLine;
import org.fuin.provewalk.surface.cli.CommandResult;

/**
 * Reads the person's server over SSH, without the help of Porelo's window. Its address is a secret of the person: nothing
 * that this class returns or throws contains it.
 */
public final class Server {

    /** The user that Porelo's setup makes for the work if the person logs in as root. */
    static final String WORKER = "agents";

    /** What SSH says when only a key could open the door, and the one of the person does not. */
    static final String ONLY_KEYS = "Permission denied (publickey).";

    static final String ROOT = "root";

    /** The exit code of ssh itself, if there was no connection. */
    private static final int NO_CONNECTION = 255;

    private static final String UNNAMED = "<the server>";

    private static final ObjectMapper JSON = new ObjectMapper();

    private final CommandLine commandLine = CommandLine.unrecorded();

    /** Where the setup keeps what it has added. The directory stays, because it has the lock. */
    private static final String RECORDS = "/var/lib/porelo";

    /** A port that nothing of Ubuntu or Porelo uses. */
    private static final int PORT = 47281;

    private static final String LISTENER = "porelo-journeys-listener";

    private static final String LISTENS = "ss -H -tln 'sport = :" + PORT + "' | grep -q .";

    private static final Pattern DROPS_ALL_ELSE =
            Pattern.compile("(?m)^table inet [^\\n]*\\{\\n(?:[^}].*\\n|\\n)*?.*hook input [^\\n]*policy drop;");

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

    /**
     * What a setup has left there: packages, also those of which only the configuration is left, the user for the work and
     * what it had, the source of the packages, and what the server lists as added. The closed firewall and the login by
     * key alone may stay, so they do not count.
     */
    List<String> traces() throws IOException, InterruptedException {
        return traces("");
    }

    /** As {@link #traces()}, and that a setup has ever been there. */
    List<String> tracesOfAnySetup() throws IOException, InterruptedException {
        return traces(RECORDS + " ");
    }

    private List<String> traces(String more) throws IOException, InterruptedException {
        return read(ROOT, packages("porelo*")
                + "; getent passwd " + WORKER + " >/dev/null; case $? in 0) echo " + WORKER + " ;; 2) ;; *) exit 4 ;; esac"
                + "; for f in /etc/apt/sources.list.d/porelo.list /usr/share/keyrings/porelo.gpg /home/" + WORKER
                + "; do if [ -e $f ]; then echo $f; fi; done"
                + (more.isEmpty() ? "" : "; if [ -e " + more + "]; then echo " + more + "; fi")
                + "; r=" + RECORDS + "/added.jsonl; if [ -e $r ]; then sed -E '/\"kind\":\"(firewall|ssh)\"/d; "
                + "s/.*\"kind\":\"([a-z]*)\".*/recorded: \\1/' $r; fi").lines().map(String::strip).toList();
    }

    /** All packages that are there, also those of which only the configuration is left. */
    List<String> packages() throws IOException, InterruptedException {
        return read(ROOT, packages("")).lines().sorted().toList();
    }

    /** Whether the person has said which key the server shows on its own console. */
    boolean namesItsKey() {
        return Files.isReadable(workstation.serverFingerprint());
    }

    /**
     * The fingerprint of the server's key, as the person has read it on the server's own console. It is not asked over the
     * network, where somebody could stand between.
     */
    String fingerprint() throws IOException {
        final String fingerprint = Files.readString(workstation.serverFingerprint()).strip();
        if (!fingerprint.matches("SHA256:[A-Za-z0-9+/]{43}")) {
            throw new IOException("The file " + workstation.serverFingerprint() + " has something else than one fingerprint");
        }
        return fingerprint;
    }

    /** Whether root lets in the person with this public key. */
    boolean takes(Path publicKey) throws IOException, InterruptedException {
        final String key = Files.readString(publicKey).split(" ")[1];
        return read(ROOT, "cat ~/.ssh/authorized_keys").lines().anyMatch(line -> line.contains(" " + key));
    }

    /** Which of these packages are installed. */
    Set<String> installed(Set<String> packages) throws IOException, InterruptedException {
        final Set<String> installed = new TreeSet<>();
        packages().stream().filter(packages::contains).forEach(installed::add);
        return installed;
    }

    /** Lists packages by their names, or all. The exit code 1 says that there is none, and a higher one is an error. */
    private static String packages(String names) {
        return "l=$(dpkg-query -W -f '${Package} ${db:Status-Status}\\n' " + (names.isEmpty() ? "" : "'" + names + "' ")
                + "2>/dev/null); [ $? -le 1 ] || exit 3; printf '%s\\n' \"$l\" | awk '$2 == \"installed\" {print $1}"
                + " $2 != \"installed\" && $2 != \"not-installed\" && NF {print $1 \" (\" $2 \")\"}'";
    }

    /** The user whom the person's key lets in for the work. */
    String worker() throws IOException, InterruptedException {
        return read(WORKER, "id -un").strip();
    }

    /** Whether somebody is about to type a passphrase for a new vault, and the terminal no longer shows what is typed. */
    boolean waitsForPassphrase() throws IOException, InterruptedException {
        // The brackets keep this command itself out of the list.
        return read(WORKER, "t=$(ps -u " + WORKER + " -o tty=,args= | awk '/[p]orelo (setup|vault init)/ && $1 ~ /^pts/ {print $1; exit}')"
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

    /** How the server answers somebody who comes without a key. It names every way in that is still open. */
    String answerWithoutKey(String user) throws IOException, InterruptedException {
        return refusal(run(user, "true", "-o", "PreferredAuthentications=none"));
    }

    /**
     * What the firewall lets in besides SSH. Its rules alone do not say it, because one can let in everything. So somebody
     * listens on the server for a moment, and the person's PC tries to reach them.
     */
    List<String> openings() throws IOException, InterruptedException {
        final List<String> openings = new ArrayList<>();
        // Only a table of this family counts for IPv4 and IPv6. The person's PC may have no IPv6 to try it.
        if (!DROPS_ALL_ELSE.matcher(read(ROOT, "nft list ruleset")).find()) {
            openings.add("no rule for IPv4 and IPv6 drops the rest");
        }
        read(ROOT, "systemctl stop " + LISTENER + " 2>/dev/null; systemd-run --quiet --collect --unit=" + LISTENER
                + " python3 -c 'import socket, time; s = socket.create_server((\"::\", " + PORT
                + "), family=socket.AF_INET6, dualstack_ipv6=True); time.sleep(60)'"
                + "; for i in 1 2 3 4 5 6 7 8 9 10; do " + LISTENS + " && exit 0; sleep 0.5; done; exit 5");
        // SSH says "connect to host" only if nobody could be reached. Everything else comes from a connection.
        final CommandResult knock = run(ROOT, "true", "-p", String.valueOf(PORT), "-o", "ConnectTimeout=5");
        // If nobody listens any more, the answer says nothing about the firewall.
        read(ROOT, LISTENS + " || exit 5; systemctl stop " + LISTENER);
        if (!knock.err().contains("connect to host")) {
            openings.add("port " + PORT);
        }
        return openings;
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
