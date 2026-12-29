package org.fuin.porelo.journeys;

import java.awt.Point;
import java.awt.Rectangle;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.fuin.provewalk.core.Timeline;
import org.fuin.provewalk.display.Viewer;
import org.fuin.provewalk.surface.desktop.App;
import org.fuin.provewalk.surface.desktop.AppUi;
import org.fuin.provewalk.surface.desktop.Element;

/** Plays the pages on which Porelo's window sets up a machine. What it does to the server, the small program ssh reads. */
final class StandInSetupWindow implements WindowProgram {

    /** What can go wrong. */
    enum Fault {
        /** The window asks about the work, but suggests no server. */
        NO_SUGGESTION,
        /** Somebody else answers at the address. */
        OTHER_KEY,
        /** What should only be shown is done. */
        SHOWING_INSTALLS,
        /** The window leaves out what the person has chosen. */
        OTHER_CHOICE,
        /** The commands on the server end with an error. */
        INSTALL_FAILS,
        /** One of the chosen packages is left out. */
        ONE_PACKAGE_LESS,
        /** The terminal asks, but still shows what is typed. */
        TERMINAL_ECHOES,
        /** The terminal never asks for a passphrase. */
        NO_QUESTION,
        /** The terminal ends without having made the vault. */
        NO_VAULT,
        /** The setup is done, but the server still takes passwords. */
        PASSWORDS_STAY,
        /** Root needs a key, but the user for the work can still come with a password. */
        WORKER_PASSWORD_STAYS,
        /** The setup is done, but the firewall lets in everything. */
        FIREWALL_OPEN,
        /** The firewall would drop everything, but one rule lets everything in. */
        FIREWALL_LEAKS,
        /** The firewall only knows IPv4. */
        FIREWALL_IPV4_ONLY,
        /** The window opens the list of commands, but nothing stands there. */
        NO_COMMAND,
        /** The window says that nothing is missing, but the server says otherwise. */
        INCOMPLETE,
        /** Something on the server stands in the way of taking Porelo off. */
        TAKING_OFF_FAILS,
        /** The window says that Porelo is off, but its user is still there. */
        USER_STAYS,
        /** The user is gone, but not what it had. */
        HOME_STAYS,
        /** The server still has it in its list of what the setup has added. */
        RECORD_STAYS,
        /** Porelo is gone, and with it the closed firewall. */
        FIREWALL_OPENS_AGAIN,
        /** A package that came with Porelo is still there. */
        PACKAGE_STAYS,
        /** A package that was there before is gone as well. */
        PACKAGE_LOST,
        /** The machine is still in the window. */
        ROW_STAYS
    }

    private static final int HEIGHT = 10;

    /** So often the window is read before it goes on after the terminal has ended. */
    private static final int READS_AFTER_TERMINAL = 2;

    private static final String WHERE = "Where";

    private static final List<String> PAGES = List.of(WHERE, MachineSetup.MACHINE, MachineSetup.USE, MachineSetup.PARTS,
            MachineSetup.REVIEW, MachineSetup.INSTALL);

    private final Path server;

    private final Workstation workstation;

    final Set<Fault> faults = new HashSet<>();

    final List<String> missing = new ArrayList<>();

    /** The passphrases as they were typed. */
    final List<String> typed = new ArrayList<>();

    int open;

    StandInSetupWindow(Path server, Workstation workstation) {
        this.server = server;
        this.workstation = workstation;
    }

    @Override
    public List<String> missing() {
        return List.of();
    }

    @Override
    public List<String> missingForPasting() {
        return missing;
    }

    /** Nothing here takes long. */
    @Override
    public Duration limit() {
        return Duration.ofSeconds(1);
    }

    @Override
    public App start(Timeline timeline, Viewer viewer) throws IOException {
        open++;
        Files.createDirectories(workstation.window());
        return new App(new Page(), timeline, workstation.cache().resolve("screenshots"), viewer, Duration.ZERO);
    }

    /** Every element has a row of its own. */
    private final class Page implements AppUi {

        private boolean atTheEnd;

        private String page = "work";

        private String name = WindowMachineSetup.PROPOSED_NAME;

        private String address = "";

        private String login = "";

        private String focus = "";

        private boolean compared;

        private boolean moreParts;

        private boolean added;

        private boolean showsCommand;

        /** How often the window still shows that its terminal has ended. */
        private int terminalOver;

        /** What the dialog says at last. */
        private String end = "";

        private final Set<String> chosen = new HashSet<>(Set.of("Message filter"));

        private Point pointer = new Point();

        private final List<Element> shown = new ArrayList<>();

        @Override
        public List<Element> elements() {
            shown.clear();
            switch (page) {
                case "work" -> {
                    menu();
                    add("header", WindowTasks.WORK, "", Set.of());
                    button(WindowTasks.NEW_WORK);
                }
                case "machines" -> {
                    menu();
                    // The one of the title bar, which stands above the page.
                    button(WindowTasks.ANOTHER_MACHINE);
                    add("header", WindowTasks.MACHINES, "", Set.of());
                    add("panel", WindowTasks.MACHINES, "", Set.of());
                    button(WindowTasks.ANOTHER_MACHINE);
                    button(WindowTasks.WHICH_SERVER);
                    button(WindowTasks.REFRESH_MACHINES);
                }
                case "advisor" -> {
                    menu();
                    // Every page has it in the title bar.
                    button(WindowTasks.ANOTHER_MACHINE);
                    add("header", WindowTasks.WHICH_SERVER, "", Set.of());
                    if (!faults.contains(Fault.NO_SUGGESTION)) {
                        add("panel", "S\nA virtual server\n" + WindowTasks.LOOK_FOR + "a VPS.", "", Set.of());
                    }
                    button(WindowTasks.BACK_TO_MACHINES);
                }
                case "health", "machine" -> {
                    menu();
                    button(WindowTasks.MACHINES);
                    if (page.equals("machine")) {
                        add("panel", WindowMachineSetup.READY, "", Set.of());
                        button("Check again");
                        button(WindowMachineSetup.TAKE_OFF);
                    }
                }
                case "taking off" -> takingOff();
                default -> wizard();
            }
            return List.copyOf(shown);
        }

        /** The entry of a machine says its state, too. */
        private void menu() {
            button(WindowTasks.WORK + "\n" + WindowTasks.WORK);
            button(WindowTasks.MACHINES + "\n" + WindowTasks.MACHINES);
            button("this machine, connected\nthis machine");
            if (added) {
                button(name + ", connected\n" + name);
            }
        }

        private void takingOff() {
            add("panel", "Alert", "", Set.of());
            if (end.isEmpty()) {
                add("panel", WindowMachineSetup.LOST, "", Set.of());
                button(WindowMachineSetup.TAKE_OFF_NOW);
            } else {
                add("panel", end, "", Set.of());
                button(end.equals(WindowMachineSetup.IS_OFF) ? WindowMachineSetup.CLOSE : "Ask again");
            }
        }

        private void wizard() {
            add("panel", "Alert", "", Set.of());
            add("panel", "Step " + (PAGES.indexOf(page) + 1) + " of 6: " + page, "", Set.of());
            switch (page) {
                case WHERE -> {
                    add("radio button", WindowMachineSetup.OVER_SSH + "\nA server, or another computer.", "", Set.of());
                    field(WindowMachineSetup.ADDRESS, address);
                    field(WindowMachineSetup.LOGIN, login);
                    action(WindowMachineSetup.NEXT, !address.isEmpty() && !login.isEmpty());
                }
                case MachineSetup.MACHINE -> {
                    add("text", "", faults.contains(Fault.OTHER_KEY) ? "SHA256:other (ED25519)" : read("key") + " (ED25519)", Set.of());
                    box(WindowMachineSetup.COMPARED, compared);
                    if (compared) {
                        add("panel", WindowMachineSetup.FOUND, "", Set.of());
                        // It has a value from the beginning, so it does not say its label.
                        field("", name);
                    }
                    action(WindowMachineSetup.NEXT, compared);
                }
                case MachineSetup.USE -> {
                    add("radio button", WindowMachineSetup.OWN_WORK + "\nIts firewall is closed.", "", Set.of());
                    button(WindowMachineSetup.NEXT);
                }
                case MachineSetup.PARTS -> {
                    box("Claude Code", chosen.contains("Claude Code"));
                    if (moreParts) {
                        box("Message filter", chosen.contains("Message filter"));
                        box("Chat", chosen.contains("Chat"));
                    } else {
                        button(WindowMachineSetup.MORE_PARTS);
                    }
                    button(WindowMachineSetup.NEXT);
                }
                case MachineSetup.REVIEW -> {
                    add("panel", faults.contains(Fault.OTHER_CHOICE) ? "Porelo, Claude Code and the message filter"
                            : "Porelo, Claude Code, the message filter and the chat", "", Set.of());
                    button(WindowMachineSetup.SHOW);
                    if (showsCommand) {
                        add("text", "", "sh porelo-setup.sh --user agents --close-server", Set.of());
                    }
                    button(WindowMachineSetup.RUN);
                }
                default -> {
                    if (terminalOver > 0) {
                        // Also after a good end, until the connection to the server is closed.
                        button("Open it again");
                        button("Check again");
                        terminalOver -= faults.contains(Fault.NO_VAULT) ? 0 : 1;
                    } else if (!end.isEmpty()) {
                        button(end);
                    } else {
                        add("panel", WindowMachineSetup.PASSPHRASE, "", Set.of());
                    }
                }
            }
        }

        private void field(String label, String value) {
            add("text", label, value, Set.of());
        }

        private void box(String label, boolean checked) {
            add("check box", label + "\nSome words about it.", "", checked ? Set.of("checked") : Set.of());
        }

        private void button(String label) {
            action(label, true);
        }

        private void action(String label, boolean usable) {
            add("button", label, "", usable ? Set.of(Element.CLICKABLE) : Set.of());
        }

        private void add(String role, String label, String value, Set<String> states) {
            shown.add(new Element(role, label, value, new Rectangle(0, shown.size() * HEIGHT, 100, HEIGHT), states));
        }

        @Override
        public void pointAt(Point point) {
            pointer = point;
        }

        @Override
        public void click() throws IOException {
            final Element element = elements().get(pointer.y / HEIGHT);
            final String first = element.label().lines().findFirst().orElse("");
            focus = first;
            if (element.role().equals("check box")) {
                if (first.equals(WindowMachineSetup.COMPARED)) {
                    compared = true;
                } else {
                    chosen.add(first);
                }
                return;
            }
            switch (first) {
                case WindowTasks.MACHINES -> page = "machines";
                case WindowTasks.WHICH_SERVER -> page = "advisor";
                case WindowTasks.BACK_TO_MACHINES -> page = "machines";
                case WindowTasks.ANOTHER_MACHINE -> page = WHERE;
                case WindowMachineSetup.NEXT -> page = PAGES.get(PAGES.indexOf(page) + 1);
                case WindowMachineSetup.MORE_PARTS -> moreParts = true;
                case WindowMachineSetup.SHOW -> {
                    showsCommand = !faults.contains(Fault.NO_COMMAND);
                    if (faults.contains(Fault.SHOWING_INSTALLS)) {
                        install("porelo");
                    }
                }
                case WindowMachineSetup.RUN -> install();
                case WindowMachineSetup.OPEN -> {
                    added = true;
                    page = "health";
                }
                case WindowMachineSetup.TAKE_OFF -> {
                    // Before that it lies below the lower edge of the window, where a click reaches nothing.
                    if (atTheEnd) {
                        end = "";
                        page = "taking off";
                    }
                }
                case WindowMachineSetup.TAKE_OFF_NOW -> takeOff();
                case WindowMachineSetup.CLOSE -> page = "machines";
                default -> {
                    if (first.equals(name + ", connected")) {
                        page = "machine";
                        atTheEnd = false;
                    }
                }
            }
        }

        private void install() throws IOException {
            page = MachineSetup.INSTALL;
            if (faults.contains(Fault.INSTALL_FAILS)) {
                end = "Try again";
                return;
            }
            install("porelo", "porelo-agent-claude", "podman");
            if (!faults.contains(Fault.ONE_PACKAGE_LESS)) {
                install("porelo-matrix-homeserver");
            }
            change("agents");
            changeIf(Fault.PASSWORDS_STAY, "passwords");
            changeIf(Fault.WORKER_PASSWORD_STAYS, "worker-passwords");
            changeIf(Fault.INCOMPLETE, "incomplete");
            changeIf(Fault.TERMINAL_ECHOES, "echoes");
            changeIf(Fault.FIREWALL_LEAKS, "leaky");
            changeIf(Fault.FIREWALL_IPV4_ONLY, "ipv4-only");
            change("record");
            change("setup-was-here");
            if (!faults.contains(Fault.FIREWALL_OPEN)) {
                change("closed");
            }
            if (!faults.contains(Fault.NO_QUESTION)) {
                change("asks");
            }
        }

        private void takeOff() throws IOException {
            if (faults.contains(Fault.TAKING_OFF_FAILS)) {
                end = "The machine did not say what taking Porelo off means.";
                return;
            }
            final List<String> left = new ArrayList<>(List.of("bash", "openssh-server"));
            if (faults.contains(Fault.PACKAGE_STAYS)) {
                left.add("podman");
            }
            if (faults.contains(Fault.PACKAGE_LOST)) {
                left.remove("bash");
            }
            Files.write(server.resolve("packages"), left);
            if (!faults.contains(Fault.USER_STAYS)) {
                Files.delete(server.resolve("agents"));
            }
            changeIf(Fault.HOME_STAYS, "home");
            changeIf(Fault.RECORD_STAYS, "recorded");
            if (faults.contains(Fault.FIREWALL_OPENS_AGAIN)) {
                Files.delete(server.resolve("closed"));
            }
            added = faults.contains(Fault.ROW_STAYS);
            end = WindowMachineSetup.IS_OFF;
        }

        private void install(String... packages) throws IOException {
            Files.write(server.resolve("packages"), List.of(packages), StandardOpenOption.APPEND);
        }

        private void changeIf(Fault fault, String state) throws IOException {
            if (faults.contains(fault)) {
                change(state);
            }
        }

        private void change(String state) throws IOException {
            Files.writeString(server.resolve(state), "");
        }

        private String read(String state) {
            try {
                return Files.readString(server.resolve(state)).strip();
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
        }

        @Override
        public void type(String text) {
            if (page.equals(MachineSetup.INSTALL)) {
                typed.add(text);
            } else if (focus.equals(WindowMachineSetup.LOGIN)) {
                login = text;
            } else {
                name = text;
            }
        }

        @Override
        public void paste(String text) {
            address = text;
        }

        @Override
        public void turnWheel(int steps) {
            // Only the page of a machine is longer than the window.
            atTheEnd = page.equals("machine") && steps > 0;
        }

        /** The terminal has the cursor from the beginning. */
        @Override
        public void press(String keys) throws IOException {
            if (page.equals(MachineSetup.INSTALL) && keys.equals("Return") && typed.size() == 2) {
                terminalOver = READS_AFTER_TERMINAL;
                if (!faults.contains(Fault.NO_VAULT)) {
                    change("vault");
                    end = WindowMachineSetup.OPEN;
                }
            }
        }

        @Override
        public void screenshot(Path file) throws IOException {
            Files.writeString(file, "picture");
        }

        @Override
        public void close() {
            open--;
        }
    }
}
