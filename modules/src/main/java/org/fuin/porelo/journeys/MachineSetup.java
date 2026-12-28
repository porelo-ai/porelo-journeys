package org.fuin.porelo.journeys;

import java.util.List;
import java.util.Set;

/** The pages on which a person sets up a new machine, in their order. Every method ends on the next page. */
public interface MachineSetup {

    String IDENTITY = "1. Your person identity";

    String ADDRESS = "2. Where it is";

    String PREPARE = "3. Preparing it";

    String CONNECT = "4. Reaching it as " + Server.WORKER;

    String VAULT = "5. The vault";

    String DRIVE = "6. Your own drive (optional)";

    String LOCK = "7. Closing the way root came in (optional)";

    /** Whether the person sees the page with this title. */
    boolean shows(String page) throws Exception;

    /** Adds a machine that is new, and on which the person is an administrator. */
    void begin(String name) throws Exception;

    /** The person says who they are with the key in their SSH agent. */
    void identify() throws Exception;

    /** Enters the address, and returns what the window shows of the server's key. The window waits for {@link #trust()}. */
    String askForKey(String address) throws Exception;

    /** The person knows the key, and logs in. */
    void trust() throws Exception;

    /** Asks the server what it can get, and chooses these packages. */
    void choose(List<String> packages) throws Exception;

    /** The packages that are chosen. */
    Set<String> chosen() throws Exception;

    /** Lets the window show what the setup would do. */
    void preview() throws Exception;

    /** Whether the person has seen what the setup would do, and can run it. */
    boolean canInstall() throws Exception;

    /** Runs the setup. */
    void install() throws Exception;

    /** Connects as the user for the work. */
    void connect() throws Exception;

    /** Opens the terminal in which the vault is made. It asks for a passphrase some time later. */
    void openVaultTerminal() throws Exception;

    /** Types a passphrase into that terminal. It is not saved. */
    void enterPassphrase(String passphrase) throws Exception;

    /** Waits until the vault is there. */
    void awaitVault() throws Exception;

    /** Goes on without a drive, and turns off the login as root and with a password. */
    void lock() throws Exception;

    /** Ends the setup, and sees whether the machine can work. */
    void finish(String name) throws Exception;

    /** The names of all machines in the window. */
    Set<String> machines() throws Exception;
}
