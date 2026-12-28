package org.fuin.porelo.journeys;

import java.awt.Point;
import java.awt.Rectangle;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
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
        /** Somebody else answers at the address. */
        OTHER_KEY,
        /** What should only be shown is done. */
        SHOWING_INSTALLS,
        /** The commands on the server end with an error. */
        INSTALL_FAILS,
        /** One of the chosen packages is left out. */
        ONE_PACKAGE_LESS,
        /** The window goes on without having set up the connection. */
        NOT_CONNECTED,
        /** The terminal asks, but still shows what is typed. */
        TERMINAL_ECHOES,
        /** The terminal never asks for a passphrase. */
        NO_QUESTION,
        /** The window says that root is locked out, but the server still takes passwords. */
        PASSWORDS_STAY,
        /** Root is locked out, but the user for the work can still come with a password. */
        WORKER_PASSWORD_STAYS,
        /** The window says that nothing is missing, but the server says otherwise. */
        INCOMPLETE
    }

    private static final int HEIGHT = 10;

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

        private String page = "work";

        private String name = "";

        private String address = "";

        private String focus = "";

        private boolean administrator;

        private boolean isNew;

        private boolean added;

        /** Whether the step of the current page is done. */
        private boolean done;

        private final Set<String> chosen = new HashSet<>();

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
                    button(WindowTasks.ANOTHER_MACHINE);
                    menu();
                    add("header", WindowTasks.MACHINES, "", Set.of());
                    add("panel", WindowTasks.MACHINES, "", Set.of());
                    button(WindowTasks.ANOTHER_MACHINE);
                    button(WindowTasks.REFRESH_MACHINES);
                }
                case "health", "machine" -> {
                    menu();
                    button(WindowTasks.MACHINES);
                    add("panel", "Connected to " + name + ", Porelo 1.0", "", Set.of());
                    if (page.equals("machine")) {
                        add("panel", WindowMachineSetup.READY, "", Set.of());
                    }
                }
                case "choice" -> button(WindowMachineSetup.NEW_MACHINE);
                default -> dialog();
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

        private void dialog() {
            add("panel", "Alert", "", Set.of());
            if (!page.equals("form")) {
                add("panel", page, "", Set.of());
            }
            switch (page) {
                case "form" -> form();
                case MachineSetup.IDENTITY -> action(WindowMachineSetup.IDENTIFY, true);
                case MachineSetup.ADDRESS -> {
                    add("text", address.isEmpty() ? WindowMachineSetup.SERVER : "", address, Set.of());
                    action(WindowMachineSetup.LOG_IN, !address.isEmpty());
                }
                case MachineSetup.PREPARE -> prepare();
                case MachineSetup.CONNECT -> action(WindowMachineSetup.REACH, !done);
                case MachineSetup.VAULT -> action(WindowMachineSetup.OPEN_TERMINAL, true);
                case MachineSetup.LOCK -> action(WindowMachineSetup.TURN_OFF, true);
                default -> { }
            }
            switch (page) {
                case "trust" -> {
                    add("text", "", faults.contains(Fault.OTHER_KEY) ? "ED25519 SHA256:other" : "ED25519 " + read("key"), Set.of());
                    button(WindowMachineSetup.TRUST);
                }
                case MachineSetup.LOCK -> button(WindowMachineSetup.WATCH);
                default -> action(WindowMachineSetup.NEXT, done);
            }
            if (done && page.equals(MachineSetup.ADDRESS)) {
                add("text", "", "Logged in as root on ███", Set.of());
            }
            if (done && page.equals(MachineSetup.VAULT)) {
                add("text", "", WindowMachineSetup.VAULT_DONE, Set.of());
            }
            if (done && page.equals(MachineSetup.LOCK)) {
                add("text", "", WindowMachineSetup.TURNED_OFF, Set.of());
            }
        }

        private void form() {
            add("text", name.isEmpty() ? WindowMachineSetup.NAME : "", name, Set.of());
            button(WindowMachineSetup.ADMINISTRATOR);
            button(WindowMachineSetup.IS_ADMINISTRATOR);
            if (administrator) {
                button("How to reach it");
            }
            if (isNew) {
                add("text", "", Server.WORKER, Set.of());
            }
        }

        private void prepare() {
            button(WindowMachineSetup.LIST);
            if (!chosen.isEmpty()) {
                for (final String choice : List.of("porelo-agent-claude", "porelo-agent-claude-extra", "porelo-matrix-homeserver")) {
                    add("check box", choice + " — for something", "", chosen.contains(choice) ? Set.of("checked") : Set.of());
                }
                button(WindowMachineSetup.SHOW);
            }
            if (chosen.contains("commands")) {
                action(WindowMachineSetup.RUN, !done);
            }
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
                chosen.add(first.substring(0, first.indexOf(' ')));
                return;
            }
            switch (first) {
                case WindowTasks.MACHINES -> page = "machines";
                case WindowTasks.ANOTHER_MACHINE -> page = "form";
                case WindowMachineSetup.IS_ADMINISTRATOR -> administrator = true;
                case WindowMachineSetup.NEW_MACHINE -> {
                    isNew = true;
                    page = "form";
                }
                case WindowMachineSetup.IDENTIFY, WindowMachineSetup.TURN_OFF -> done = true;
                case WindowMachineSetup.LOG_IN -> page = "trust";
                case WindowMachineSetup.TRUST -> {
                    page = MachineSetup.ADDRESS;
                    done = true;
                }
                case WindowMachineSetup.LIST -> chosen.add("");
                case WindowMachineSetup.SHOW -> {
                    chosen.add("commands");
                    if (faults.contains(Fault.SHOWING_INSTALLS)) {
                        Files.writeString(server.resolve("packages"), "porelo\n");
                    }
                }
                case WindowMachineSetup.RUN -> install();
                case WindowMachineSetup.REACH -> {
                    if (!faults.contains(Fault.NOT_CONNECTED)) {
                        final Path config = workstation.ssh().resolve("config");
                        Workstation.createDirectoryOf(config);
                        Files.writeString(config, "Host porelo-" + name + "\n    User agent\n");
                    }
                    done = true;
                }
                case WindowMachineSetup.OPEN_TERMINAL -> {
                    focus = "terminal";
                    if (!faults.contains(Fault.NO_QUESTION)) {
                        change("asks");
                    }
                    if (faults.contains(Fault.TERMINAL_ECHOES)) {
                        change("echoes");
                    }
                }
                case WindowMachineSetup.NEXT -> next();
                case WindowMachineSetup.WATCH -> {
                    added = true;
                    page = "health";
                }
                default -> {
                    if (first.equals(name + ", connected")) {
                        page = "machine";
                    }
                }
            }
            if (first.equals(WindowMachineSetup.TURN_OFF)) {
                change("root-closed");
                if (faults.contains(Fault.PASSWORDS_STAY)) {
                    change("passwords");
                }
                if (faults.contains(Fault.WORKER_PASSWORD_STAYS)) {
                    change("worker-passwords");
                }
            }
        }

        private void install() throws IOException {
            if (faults.contains(Fault.INSTALL_FAILS)) {
                return;
            }
            final List<String> packages = new ArrayList<>(List.of("porelo"));
            chosen.stream().filter(choice -> choice.startsWith("porelo-")).sorted().forEach(packages::add);
            if (faults.contains(Fault.ONE_PACKAGE_LESS)) {
                packages.remove(packages.size() - 1);
            }
            Files.write(server.resolve("packages"), packages);
            change("agent");
            if (faults.contains(Fault.INCOMPLETE)) {
                change("incomplete");
            }
            done = true;
        }

        private void next() {
            final List<String> pages = List.of(MachineSetup.IDENTITY, MachineSetup.ADDRESS, MachineSetup.PREPARE,
                    MachineSetup.CONNECT, MachineSetup.VAULT, MachineSetup.DRIVE, MachineSetup.LOCK);
            page = pages.get(pages.indexOf(page) + 1);
            // The drive is optional.
            done = page.equals(MachineSetup.DRIVE);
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
            if (focus.equals("terminal")) {
                typed.add(text);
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
            // Every page fits.
        }

        /** The answer of the second list has no place that can be trusted, so the person goes on with the keyboard. */
        @Override
        public void press(String keys) throws IOException {
            if (page.equals("form") && keys.equals("space")) {
                if (isNew) {
                    page = MachineSetup.IDENTITY;
                    done = false;
                } else {
                    page = "choice";
                }
            } else if (page.equals(MachineSetup.VAULT) && keys.equals("Return") && typed.size() == 2) {
                change("vault");
                done = true;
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
