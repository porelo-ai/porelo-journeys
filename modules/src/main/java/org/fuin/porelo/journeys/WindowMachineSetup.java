package org.fuin.porelo.journeys;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import org.fuin.provewalk.surface.desktop.App;
import org.fuin.provewalk.surface.desktop.AppFailedException;
import org.fuin.provewalk.surface.desktop.Element;

/** Sets up a machine in Porelo's window. Its controls are found by what they say, in English. */
final class WindowMachineSetup implements MachineSetup {

    static final String OVER_SSH = "A machine I reach over SSH";

    static final String ADDRESS = "Address";

    static final String LOGIN = "Login";

    static final String COMPARED = "I compared this key";

    static final String FOUND = "What is there";

    static final String NAME = "Name";

    /** The name that the window proposes, or the beginning of it. */
    static final String PROPOSED_NAME = "Porelo";

    static final String OWN_WORK = "It is a server for my work with Porelo";

    static final String MORE_PARTS = "Show more parts";

    static final String INSTALLED = "Installed";

    static final String SHOW = "Show what runs on the machine";

    /** Whatever the person has chosen, this program does it. */
    static final String COMMAND = "porelo-setup.sh";

    static final String NEXT = "Next";

    static final String RUN = "Install Porelo";

    static final String PASSPHRASE = "What you type goes straight to the machine. This window does not keep it.";

    static final String OPEN = "Open the machine";

    /** What the window offers if something did not come to its end. */
    static final Set<String> STOPPED = Set.of("Try again", "Connect again", "Check again", "Ask again");

    static final String READY = "Ready to work";

    static final String TAKE_OFF = "Take Porelo off…";

    static final String LOST = "This is lost for good";

    static final String TAKE_OFF_NOW = "Take Porelo off";

    static final String IS_OFF = "Porelo was taken off. The machine itself stays yours.";

    static final String CLOSE = "Close";

    private static final String KEY = "SHA256:";

    private static final String CHECK_BOX = "check box";

    /** How the window calls the dialog in which everything happens. */
    private static final String DIALOG = "Alert";

    /** The longest page needs 25 steps, and more do no harm. */
    private static final int TO_THE_END = 30;

    /** The parts are installed one after the other, over the network. */
    private static final Duration INSTALL_LIMIT = Duration.ofMinutes(25);

    private final App app;

    private final Duration limit;

    WindowMachineSetup(App app, Duration limit) {
        this.app = app;
        this.limit = limit;
    }

    @Override
    public boolean shows(String page) throws Exception {
        return sees(page(page));
    }

    @Override
    public void begin(String address, String login) throws Exception {
        // A small button with the same name stands at the top of every page.
        final int top = app.await("the title \"" + WindowTasks.MACHINES + "\"", element -> element.role().equals("panel")
                && element.label().equals(WindowTasks.MACHINES), limit).bounds().y;
        app.click(button(WindowTasks.ANOTHER_MACHINE), Element.button(WindowTasks.ANOTHER_MACHINE)
                .and(element -> element.bounds().y > top), limit);
        app.click("the answer \"" + OVER_SSH + "\"", Element.says(OVER_SSH), limit);
        app.pasteUnsaved("the address of the server", Element.field(ADDRESS), address, limit);
        app.fill("the login", Element.field(LOGIN), login, limit);
        app.read();
        next(MACHINE);
    }

    @Override
    public String key() throws Exception {
        final Element key = app.await("the key of the server", element -> text(element).contains(KEY), limit);
        app.read();
        return text(key);
    }

    @Override
    public void trust(String name) throws Exception {
        app.click("the box \"" + COMPARED + "\"", box(COMPARED), limit);
        app.await("what is on the server", Element.says(FOUND), limit);
        app.read();
        // A field can lose its label once it has a value.
        app.fill("the name of the machine", Element.field(NAME).or(element -> element.role().equals(Element.FIELD)
                && element.value().startsWith(PROPOSED_NAME)), name, limit);
        app.read();
        app.screenshot("compared");
        next(USE);
    }

    @Override
    public void useForOwnWork() throws Exception {
        app.read();
        app.click("the answer \"" + OWN_WORK + "\"", Element.says(OWN_WORK), limit);
        app.read();
        app.screenshot("use");
        next(PARTS);
    }

    @Override
    public void choose(String agent, String part) throws Exception {
        app.read();
        tick(agent);
        if (app.elements().stream().noneMatch(box(part))) {
            app.click(button(MORE_PARTS), Element.button(MORE_PARTS), limit);
        }
        tick(part);
        app.read();
        app.screenshot("parts");
        next(REVIEW);
    }

    private void tick(String name) throws Exception {
        app.await("the box \"" + name + "\"", box(name), limit);
        if (app.elements().stream().noneMatch(box(name).and(WindowMachineSetup::isChecked))) {
            app.click("the box \"" + name + "\"", box(name), limit);
            app.await("the chosen part " + name, box(name).and(WindowMachineSetup::isChecked), limit);
        }
    }

    /** The summary says "Porelo, Claude Code, the message filter and the chat", in the line after its title or beside it. */
    @Override
    public Set<String> chosen() throws Exception {
        final Set<String> chosen = new TreeSet<>();
        for (final Element element : app.elements()) {
            text(element).lines().filter(line -> line.startsWith(PROPOSED_NAME + ", ")).findFirst()
                    .ifPresent(line -> chosen.addAll(Arrays.asList(line.split(", | and "))));
        }
        return chosen;
    }

    @Override
    public void preview() throws Exception {
        app.read();
        app.click(button(SHOW), Element.button(SHOW), limit);
        app.await("the command", element -> text(element).contains(COMMAND), limit);
        toTheEnd();
        app.read();
        app.screenshot("commands");
    }

    @Override
    public boolean canInstall() throws Exception {
        return sees(Element.button(RUN).and(Element::usable));
    }

    @Override
    public void install() throws Exception {
        app.click(button(RUN), Element.button(RUN), limit);
        app.await("the page \"" + INSTALL + "\"", page(INSTALL), limit);
        // Much is said while it begins, and only then that the rest is left out.
        app.read();
        app.read();
        app.read();
        app.pause();
        awaitEnd("the question for the passphrase", Element.says(PASSPHRASE), INSTALL_LIMIT);
        app.watch();
        toTheEnd();
        app.screenshot("installed");
    }

    @Override
    public boolean asksForPassphrase() throws Exception {
        return sees(Element.says(PASSPHRASE));
    }

    @Override
    public void enterPassphrase(String passphrase) throws Exception {
        app.read();
        app.enterUnsaved("the passphrase of the new vault", passphrase);
        app.read();
    }

    @Override
    public void awaitReady() throws Exception {
        awaitEnd("the end of the setup", Element.button(OPEN).and(Element::usable), limit);
        app.read();
        app.screenshot("done");
    }

    @Override
    public boolean isReady() throws Exception {
        return sees(Element.button(OPEN).and(Element::usable));
    }

    @Override
    public void finish(String name) throws Exception {
        app.click(button(OPEN), Element.button(OPEN), limit);
        // The window ends the setup on one of two pages. Only the one of the machine says in a word how it is.
        app.click("the machine " + name + " in the menu", element -> name.equals(machine(element)), limit);
        app.await("that " + name + " can run work", Element.says(READY), limit);
        app.read();
        app.screenshot("ready");
    }

    @Override
    public boolean showsReadyMachine() throws Exception {
        return sees(Element.says(READY));
    }

    @Override
    public void takeOff() throws Exception {
        app.turnWheel("the page of the machine", Element.says(READY), TO_THE_END, limit);
        app.click(button(TAKE_OFF), Element.button(TAKE_OFF), limit);
        // The page itself offers to check the machine again, which is no sign of a stop.
        app.await("what is lost with Porelo", Element.says(LOST), limit);
        app.read();
        // What stays is said at the end of the list, which is longer than the dialog.
        toTheEnd();
        app.read();
        app.screenshot("before-taking-off");
        app.click(button(TAKE_OFF_NOW), Element.button(TAKE_OFF_NOW), limit);
        app.pause();
        awaitEnd("the end of taking Porelo off", Element.says(IS_OFF), INSTALL_LIMIT);
        app.watch();
        app.read();
        app.screenshot("taken-off");
        app.click(button(CLOSE), Element.button(CLOSE), limit);
        app.awaitGone("the dialog", Element.says(IS_OFF), limit);
        app.read();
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

    /**
     * Waits for the end of something long. If it has stopped, the window offers to try it again. That offer counts only if it
     * stays, since a terminal that ended well shows it, too, until the window goes on.
     */
    private void awaitEnd(String what, Predicate<Element> wanted, Duration within) throws Exception {
        final Predicate<Element> stopped = element -> element.role().equals(Element.BUTTON)
                && element.lines().stream().anyMatch(STOPPED::contains);
        final long end = System.nanoTime() + within.toNanos();
        while (stopped.test(app.await(what, wanted.or(stopped), until(end)))) {
            final Duration left = until(end);
            try {
                app.awaitGone("the offer to try it again", stopped, left.compareTo(limit) < 0 ? left : limit);
            } catch (AppFailedException ex) {
                // It names the screenshot.
                throw new AppFailedException("The window did not come to " + what + ". " + ex.getMessage());
            }
        }
    }

    private static Duration until(long end) {
        return Duration.ofNanos(Math.max(0, end - System.nanoTime()));
    }

    private boolean sees(Predicate<Element> wanted) throws Exception {
        return app.elements().stream().filter(wanted).count() == 1;
    }

    private void toTheEnd() throws Exception {
        app.turnWheel("the page", element -> element.role().equals("panel") && element.label().equals(DIALOG), TO_THE_END, limit);
    }

    /** The step that uses the new page gives the time to read it, so that a video explains each page while it is seen. */
    private void next(String page) throws Exception {
        app.click(button(NEXT), Element.button(NEXT), limit);
        app.await("the page \"" + page + "\"", page(page), limit);
    }

    /** The row of steps says where the person is, such as "Step 2 of 6: The machine". */
    private static Predicate<Element> page(String title) {
        return element -> element.lines().stream().anyMatch(line -> line.matches("Step \\d+ of \\d+: .*")
                && line.endsWith(": " + title));
    }

    private static Predicate<Element> box(String name) {
        return Element.says(name).and(element -> element.role().equals(CHECK_BOX));
    }

    private static boolean isChecked(Element element) {
        return element.states().contains("checked");
    }

    /** A text that can be copied is a value, and any other a label. */
    private static String text(Element element) {
        return element.label() + "\n" + element.value();
    }

    private static String button(String name) {
        return "the button \"" + name + "\"";
    }
}
