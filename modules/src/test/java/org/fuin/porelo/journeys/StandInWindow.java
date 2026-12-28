package org.fuin.porelo.journeys;

import java.awt.Point;
import java.awt.Rectangle;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.ProcessBuilder.Redirect;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.fuin.provewalk.core.Timeline;
import org.fuin.provewalk.display.Viewer;
import org.fuin.provewalk.surface.desktop.App;
import org.fuin.provewalk.surface.desktop.AppUi;
import org.fuin.provewalk.surface.desktop.Element;

/** Plays Porelo's window page by page. A start really makes the checkout, the gate's mirror, and the task. */
final class StandInWindow implements WindowProgram {

    /** What can go wrong. */
    enum Fault {
        /** The start ends with an error. */
        START_FAILS,
        /** The task gets another name than the checkout. */
        OTHER_NAME,
        /** One of the chosen repositories is left out. */
        ONE_LESS,
        /** The task is missing in the list. */
        NOT_LISTED,
        /** The forge takes a token over https, so the window does not offer SSH. */
        NO_SSH_NEEDED
    }

    private static final int HEIGHT = 10;

    private final Path fake;

    private final Workstation workstation;

    final Set<Fault> faults = new HashSet<>();

    final List<String> missing = new ArrayList<>();

    int open;

    int started;

    Optional<String> model = Optional.empty();

    String typedModel = "";

    StandInWindow(Path fake, Workstation workstation) {
        this.fake = fake;
        this.workstation = workstation;
    }

    @Override
    public List<String> missing() {
        return missing;
    }

    /** Nothing here takes long. */
    @Override
    public Duration limit() {
        return Duration.ofSeconds(1);
    }

    @Override
    public Duration changeLimit() {
        return Duration.ofSeconds(5);
    }

    @Override
    public Optional<String> model() {
        return model;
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

        /** The window chooses the only project of a machine by itself. */
        private String project = "Default\nAny repository";

        private final List<String> chosen = new ArrayList<>();

        private String search = "";

        private String name = "";

        private boolean ssh;

        private String focus = "";

        private Point pointer = new Point();

        private final List<Element> shown = new ArrayList<>();

        @Override
        public List<Element> elements() {
            shown.clear();
            switch (page) {
                case "work" -> button("New work");
                case "project" -> {
                    button("Project\n" + project);
                    button("Next: the repositories");
                }
                case "projects" -> {
                    button("Project\n" + project);
                    button("Default\nAny repository");
                }
                case "machine" -> button("From my forges");
                case "forges" -> forges();
                case "task" -> {
                    button("Choose an agent");
                    button("Step 5: Check and start");
                }
                case "agents" -> {
                    button("Claude Code · 1.0 · signed in");
                    button("Codex CLI · 1.0");
                }
                case "ready" -> {
                    add("text", typedModel.isEmpty() ? "Model" : "", typedModel, Set.of());
                    button("Check and start");
                }
                case "check" -> {
                    add("panel", "Name\n" + (faults.contains(Fault.OTHER_NAME) ? "other" : name), "", Set.of());
                    button("Start it");
                }
                case "failed" -> add("panel", "It did not come up. (exit code 70)", "", Set.of());
                case "running", "tasks" -> {
                    menu();
                    button("List");
                    add("button", name, "", Set.of("selected", Element.CLICKABLE));
                }
                case "list" -> {
                    menu();
                    if (faults.contains(Fault.NOT_LISTED)) {
                        add("text", "Default\non this machine", "other", Set.of());
                    } else {
                        tasks().forEach(task -> add("text", "Default\non this machine", task, Set.of()));
                    }
                }
                case "machines" -> {
                    menu();
                    button("Watch another machine…");
                    button("Watch another machine…");
                    button("Refresh every machine now");
                }
                case "needs" -> {
                    menu();
                    final String waiting = waiting();
                    if (!waiting.isEmpty()) {
                        add("panel", name + ": " + waiting + " at the gate\nDefault", "", Set.of());
                    }
                }
                default -> throw new IllegalStateException(page);
            }
            return List.copyOf(shown);
        }

        private List<String> tasks() {
            try (Stream<Path> tasks = Files.list(fake.resolve("tasks"))) {
                return tasks.map(task -> task.getFileName().toString()).toList();
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
        }

        /** What the agent has pushed since the start. */
        private String waiting() {
            try {
                final Process git = new ProcessBuilder("git", "-C", workstation.mirror(name).toString(), "rev-list",
                        "--count", "--all", "--not", "main").redirectError(Redirect.INHERIT).start();
                final String commits = new String(git.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
                return switch (commits) {
                    case "0" -> "";
                    case "1" -> "1 commit waits";
                    default -> commits + " commits wait";
                };
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
        }

        /** The menu names every page twice, and the title says which one is open. */
        private void menu() {
            for (final String entry : List.of("Tasks", "My machines", "Needs you")) {
                button(entry + "\n" + entry);
            }
            final String title = switch (page) {
                case "tasks", "list" -> "Tasks";
                case "machines" -> "My machines";
                case "needs" -> "Needs you";
                default -> "Work";
            };
            add("header", title, "", Set.of());
        }

        /** The list is long, so what the person wants is seen only after a search. */
        private void forges() {
            add("text", search.isEmpty() ? "Search the repositories of my forges" : "", search, Set.of());
            for (final String repository : List.of("other", "utils4j", "units4j", "objects4j")) {
                if (chosen.contains(repository)) {
                    add("panel", "https://example.org/" + repository + ".git\n→ " + repository + "/", "", Set.of());
                } else if (!search.isEmpty() && repository.contains(search)) {
                    add("panel", repository + "\nForge · libs/" + repository, "", Set.of());
                    add("check box", repository, "", Set.of());
                }
            }
            add("panel", "127 repositories", "", Set.of());
            if (!chosen.isEmpty()) {
                add("text", "Its name", name, Set.of());
            }
            if (!chosen.isEmpty() && !ssh && !faults.contains(Fault.NO_SSH_NEEDED)) {
                button("Use SSH for these repositories");
            } else {
                button("Next: the task");
            }
        }

        private void button(String label) {
            add("button", label, "", Set.of(Element.CLICKABLE));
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
            focus = element.role().equals("text") ? first : "";
            switch (first) {
                case "New work" -> page = "project";
                case "Project" -> page = "projects";
                case "Default" -> {
                    project = "Default\nAny repository";
                    page = "project";
                }
                case "Next: the repositories" -> page = "machine";
                case "From my forges" -> page = "forges";
                case "Next: the task" -> page = "task";
                case "Choose an agent" -> page = "agents";
                case "Claude Code · 1.0 · signed in" -> page = "ready";
                case "Use SSH for these repositories" -> ssh = true;
                case "Check and start" -> page = "check";
                case "Start it" -> begin();
                case "Tasks" -> page = "tasks";
                case "List" -> page = "list";
                case "My machines" -> page = "machines";
                case "Needs you" -> page = "needs";
                default -> choose(element, first);
            }
        }

        private void choose(Element element, String repository) {
            if (element.role().equals("check box")) {
                chosen.add(repository);
                name = String.join("-", chosen);
            }
        }

        private void begin() throws IOException {
            started++;
            if (faults.contains(Fault.START_FAILS)) {
                page = "failed";
                return;
            }
            final List<String> directories = faults.contains(Fault.ONE_LESS) ? chosen.subList(1, chosen.size()) : chosen;
            final Path checkout = workstation.newCheckout(name);
            for (final String directory : directories) {
                Files.createDirectories(checkout.resolve(directory));
                Files.writeString(checkout.resolve(directory).resolve("README.md"), "# " + directory + "\n");
            }
            final Path task = Files.createDirectories(fake.resolve("tasks").resolve(name));
            Files.writeString(task.resolve("directories"), String.join(" ", directories));
            try {
                WorkWithAgentJourneyTest.git(checkout, "init", "--quiet", "--initial-branch=main");
                WorkWithAgentJourneyTest.git(checkout, "add", "--all");
                WorkWithAgentJourneyTest.commit(checkout, "Subtrees");
                WorkWithAgentJourneyTest.git(checkout, "clone", "--quiet", "--bare", ".", workstation.mirror(name).toString());
                WorkWithAgentJourneyTest.git(checkout, "clone", "--quiet", workstation.mirror(name).toString(),
                        task.resolve("workspace").toString());
            } catch (Exception ex) {
                throw new IOException(ex);
            }
            page = "running";
        }

        @Override
        public void type(String text) {
            if (focus.equals("Its name")) {
                name = text;
            } else if (focus.equals("Model")) {
                typedModel = text;
            } else {
                search = text;
            }
        }

        @Override
        public void press(String keys) {
            // What is typed replaces the old text here anyway.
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
