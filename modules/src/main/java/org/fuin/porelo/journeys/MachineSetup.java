package org.fuin.porelo.journeys;

import java.util.List;
import java.util.Set;

/** The pages on which a person adds a machine, in their order, and the way back. Every method ends on the next page. */
public interface MachineSetup {

    String MACHINE = "The machine";

    String USE = "Its use";

    String PARTS = "What it gets";

    String REVIEW = "Check and start";

    String INSTALL = "Install";

    /** Whether the person sees the page with this title. */
    boolean shows(String page) throws Exception;

    /** Begins to add a machine that is reached over SSH, and enters its address and who logs in. */
    void begin(String address, String login) throws Exception;

    /** What the window shows of the server's key. The window waits for {@link #trust(String)}. */
    String key() throws Exception;

    /** The person knows the key, sees what is on the machine, and gives it a name. */
    void trust(String name) throws Exception;

    /** The server is only for the person's own work, so everything but SSH is closed. */
    void useForOwnWork() throws Exception;

    /** Chooses an agent and one more part. */
    void choose(String agent, String part) throws Exception;

    /** The agents and parts that the window would install, by its own summary. */
    Set<String> chosen() throws Exception;

    /** Lets the window show what runs on the machine. */
    void preview() throws Exception;

    /** Whether the person has seen what the setup would do, and can run it. */
    boolean canInstall() throws Exception;

    /** Runs the setup until the window asks for the passphrase of the new vault. */
    void install() throws Exception;

    /** Whether the window waits for the passphrase, in a terminal that it has opened itself. */
    boolean asksForPassphrase() throws Exception;

    /** Types a passphrase into that terminal. It is not saved. */
    void enterPassphrase(String passphrase) throws Exception;

    /** Waits until the window has checked the machine and calls it ready. */
    void awaitReady() throws Exception;

    /** Whether the setup has ended well, and the machine can be opened. */
    boolean isReady() throws Exception;

    /** Opens the machine, and sees whether it can work. */
    void finish(String name) throws Exception;

    /** Whether the window shows the page of a machine that can work. */
    boolean showsReadyMachine() throws Exception;

    /** Reads what is lost, what goes, and what stays, and takes Porelo off the machine whose page is open. */
    void takeOff() throws Exception;

    /** The names of all machines in the window. */
    Set<String> machines() throws Exception;

    /** What every installation gets unless the person leaves it out. */
    List<String> ALWAYS = List.of("Porelo", "the message filter");
}
