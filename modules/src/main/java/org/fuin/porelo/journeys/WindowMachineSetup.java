package org.fuin.porelo.journeys;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import org.fuin.provewalk.surface.desktop.App;
import org.fuin.provewalk.surface.desktop.AppFailedException;
import org.fuin.provewalk.surface.desktop.Element;

/** Sets up a machine in Porelo's window. Its controls are found by what they say, in English. */
final class WindowMachineSetup implements MachineSetup {

    static final String NAME = "What to call it";

    static final String ADMINISTRATOR = "Are you an administrator there?";

    static final String IS_ADMINISTRATOR = "Yes: I may run commands as root there";

    static final String NEW_MACHINE = "A new machine";

    static final String IDENTIFY = "Use my identity";

    static final String NEXT = "Next step";

    static final String SERVER = "Server name or IP address";

    static final String LOG_IN = "Try logging in as root";

    static final String TRUST = "Trust this key";

    static final String LIST = "See what it can install";

    static final String SHOW = "Show what it would do";

    static final String RUN = "Run it as root";

    static final String REACH = "Set it up and connect";

    static final String OPEN_TERMINAL = "Open a terminal to make the vault";

    static final String VAULT_DONE = "The vault is there, and it opens with the passphrase typed.";

    static final String TURN_OFF = "Turn off root and password login";

    static final String TURNED_OFF = "Logging in as root and with a password is off.";

    static final String WATCH = "Watch it";

    static final String READY = "Ready to work";

    private static final String KEY = "SHA256:";

    private static final String CHECK_BOX = "check box";

    /** How the window calls the dialog in which everything happens. */
    private static final String DIALOG = "Alert";

    /** The longest page needs 25 steps, and more do no harm. */
    private static final int TO_THE_END = 30;

    /** It took 25 s for the list and less than a minute for the installation. The rest is for a slow mirror. */
    private static final Duration INSTALL_LIMIT = Duration.ofMinutes(10);

    private final App app;

    private final Duration limit;

    WindowMachineSetup(App app, Duration limit) {
        this.app = app;
        this.limit = limit;
    }

    @Override
    public boolean shows(String page) throws Exception {
        return app.elements().stream().filter(Element.says(page)).count() == 1;
    }

    @Override
    public void begin(String name) throws Exception {
        // A small button with the same name stands at the top of every page.
        final int top = app.await("the title \"" + WindowTasks.MACHINES + "\"", element -> element.role().equals("panel")
                && element.label().equals(WindowTasks.MACHINES), limit).bounds().y;
        app.click(button(WindowTasks.ANOTHER_MACHINE), Element.button(WindowTasks.ANOTHER_MACHINE)
                .and(element -> element.bounds().y > top), limit);
        app.fill("the name of the machine", Element.field(NAME), name, limit);
        app.click(button(ADMINISTRATOR), Element.button(ADMINISTRATOR), limit);
        app.click("the answer \"" + IS_ADMINISTRATOR + "\"", Element.says(IS_ADMINISTRATOR), limit);
        // The dialog has grown now, and Flutter 3.47 still tells the old places of its controls. The keyboard needs none.
        app.await("the question how to reach it", Element.says("How to reach it").and(Element.button("How to reach it")), limit);
        app.press("Tab", "space");
        app.click("the answer \"" + NEW_MACHINE + "\"", Element.button(NEW_MACHINE), limit);
        app.await("the user for the work", element -> element.role().equals(Element.FIELD)
                && element.value().equals(Server.WORKER), limit);
        app.read();
        app.press("Tab", "Tab", "Tab", "space");
        awaitPage(IDENTITY);
    }

    @Override
    public void identify() throws Exception {
        app.click(button(IDENTIFY), Element.button(IDENTIFY), limit);
        next(ADDRESS);
    }

    @Override
    public String askForKey(String address) throws Exception {
        app.pasteUnsaved("the address of the server", Element.field(SERVER), address, limit);
        app.read();
        app.click(button(LOG_IN), Element.button(LOG_IN), limit);
        app.await(button(TRUST), Element.button(TRUST), limit);
        app.read();
        return app.await("the key of the server", element -> element.value().contains(KEY), limit).value();
    }

    @Override
    public void trust() throws Exception {
        app.click(button(TRUST), Element.button(TRUST), limit);
        app.await("the login as root", element -> element.value().startsWith("Logged in as root"), limit);
        app.read();
        next(PREPARE);
    }

    @Override
    public void choose(List<String> packages) throws Exception {
        app.click(button(LIST), Element.button(LIST), limit);
        app.pause();
        app.await("the list of packages", Element.button(SHOW), INSTALL_LIMIT);
        app.watch();
        for (final String name : packages) {
            app.click("the package " + name, box(name).and(element -> !element.states().contains("checked")), limit);
            app.await("the chosen package " + name, box(name).and(element -> element.states().contains("checked")), limit);
        }
        app.read();
        app.screenshot("packages");
    }

    @Override
    public Set<String> chosen() throws Exception {
        final Set<String> chosen = new TreeSet<>();
        for (final Element element : app.elements()) {
            if (element.role().equals(CHECK_BOX) && element.states().contains("checked")) {
                chosen.add(element.label().split(" ", 2)[0]);
            }
        }
        return chosen;
    }

    @Override
    public void preview() throws Exception {
        toTheEnd();
        app.click(button(SHOW), Element.button(SHOW), limit);
        app.pause();
        app.await(button(RUN), Element.button(RUN), INSTALL_LIMIT);
        app.watch();
        toTheEnd();
        app.read();
        app.screenshot("commands");
    }

    @Override
    public boolean canInstall() throws Exception {
        return app.elements().stream().filter(Element.button(RUN).and(Element::usable)).count() == 1;
    }

    @Override
    public void install() throws Exception {
        runs(RUN, INSTALL_LIMIT);
        next(CONNECT);
    }

    @Override
    public void connect() throws Exception {
        runs(REACH, INSTALL_LIMIT);
        app.screenshot("connected");
        next(VAULT);
    }

    @Override
    public void openVaultTerminal() throws Exception {
        app.click(button(OPEN_TERMINAL), Element.button(OPEN_TERMINAL), limit);
    }

    @Override
    public void enterPassphrase(String passphrase) throws Exception {
        app.enterUnsaved("the passphrase of the new vault", passphrase);
        app.read();
    }

    @Override
    public void awaitVault() throws Exception {
        app.await("the new vault", element -> element.value().equals(VAULT_DONE), limit);
        app.read();
        app.screenshot("vault");
        next(DRIVE);
    }

    @Override
    public void lock() throws Exception {
        app.read();
        next(LOCK);
        app.click(button(TURN_OFF), Element.button(TURN_OFF), limit);
        app.await("the end of the login as root", element -> element.value().equals(TURNED_OFF), limit);
        app.read();
        app.screenshot("locked");
    }

    @Override
    public void finish(String name) throws Exception {
        app.click(button(WATCH), Element.button(WATCH), limit);
        app.await("the connection to " + name, element -> element.label().startsWith("Connected to " + name + ","), limit);
        app.read();
        // The window ends the setup on one of two pages. Only the one of the machine says in a word how it is.
        app.click("the machine " + name + " in the menu", element -> name.equals(machine(element)), limit);
        app.await("that " + name + " can run work", Element.says(READY), limit);
        app.read();
        app.screenshot("ready");
    }

    @Override
    public Set<String> machines() throws Exception {
        final Set<String> machines = new TreeSet<>();
        for (final Element element : app.elements()) {
            final String machine = machine(element);
            if (!machine.isEmpty()) {
                machines.add(machine);
            }
        }
        return machines;
    }

    /** The machine to which an entry of the menu leads. It says its name with its state, and then the name alone. */
    private static String machine(Element element) {
        final List<String> lines = element.lines();
        return element.role().equals(Element.BUTTON) && lines.size() == 2 && lines.get(0).startsWith(lines.get(1) + ", ")
                ? lines.get(1) : "";
    }

    /** Clicks a button that starts something long. It can be used again only if that has failed. */
    private void runs(String name, Duration within) throws Exception {
        final Predicate<Element> again = Element.button(name).and(Element::usable);
        app.click(button(name), Element.button(name), limit);
        app.await("the beginning of \"" + name + "\"", Element.button(name).and(element -> !element.usable()), limit);
        app.pause();
        toTheEnd();
        final Element end = app.await("the end of \"" + name + "\"", again.or(Element.button(NEXT).and(Element::usable)), within);
        app.watch();
        if (again.test(end)) {
            throw new AppFailedException("The window could not do \"" + name + "\". Screenshot: " + app.screenshot("stopped"));
        }
        toTheEnd();
        app.read();
    }

    private void toTheEnd() throws Exception {
        app.turnWheel("the page", element -> element.role().equals("panel") && element.label().equals(DIALOG), TO_THE_END, limit);
    }

    private void next(String page) throws Exception {
        app.click(button(NEXT), Element.button(NEXT), limit);
        awaitPage(page);
    }

    private void awaitPage(String page) throws Exception {
        app.await("the page \"" + page + "\"", Element.says(page), limit);
        app.read();
    }

    private static Predicate<Element> box(String name) {
        return element -> element.role().equals(CHECK_BOX) && element.label().startsWith(name + " ");
    }

    private static String button(String name) {
        return "the button \"" + name + "\"";
    }
}
