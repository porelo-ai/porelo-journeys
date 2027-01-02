package org.fuin.porelo.journeys;

import java.awt.Point;
import java.awt.Rectangle;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.fuin.provewalk.core.Timeline;
import org.fuin.provewalk.display.Viewer;
import org.fuin.provewalk.surface.desktop.App;
import org.fuin.provewalk.surface.desktop.AppUi;
import org.fuin.provewalk.surface.desktop.Element;

/** Plays the pages of Porelo's window on which plans are made and followed. */
final class StandInPlanWindow implements WindowProgram {

    /** What can go wrong. */
    enum Fault {
        /** Nothing waits for the person. */
        NO_QUESTION,
        /** The report gives another reason. */
        OTHER_REASON,
        /** The report names the task of the other issue. */
        OTHER_ISSUE,
        /** An agent gets no answer while the person opens the question. */
        UNANSWERED_AT_QUESTION,
        /** An agent gets no answer while the person opens the report. */
        UNANSWERED_AT_REPORT,
        /** The window does not release the plan. */
        REFUSED
    }

    static final String UNANSWERED = "no answer for the request of an agent";

    private static final int HEIGHT = 10;

    private static final int WIDE = 100;

    private final StandInPlanner planner;

    private final StandInBoard board;

    private final Workstation workstation;

    final Set<Fault> faults = EnumSet.noneOf(Fault.class);

    /** Whether this computer knows another project, so that the window asks for the one. */
    boolean severalProjects;

    /** How often somebody looks at the page of the plans before it has read its list. Until then its button does nothing. */
    int looksBeforeList;

    /** How long the agent of the analysis needs to start. */
    Duration analysisStart = Duration.ZERO;

    private long analysisAsked;

    StandInPlanWindow(StandInPlanner planner, StandInBoard board, Workstation workstation) {
        this.board = board;
        this.planner = planner;
        this.workstation = workstation;
    }

    @Override
    public List<String> missing() {
        return List.of();
    }

    @Override
    public List<String> missingForPasting() {
        return List.of();
    }

    @Override
    public Duration limit() {
        return Duration.ofSeconds(1);
    }

    @Override
    public Duration changeLimit() {
        return Duration.ofSeconds(1);
    }

    @Override
    public Optional<String> model() {
        return Optional.empty();
    }

    @Override
    public App start(Timeline timeline, Viewer viewer) throws IOException {
        Files.createDirectories(workstation.window());
        return new App(new Page(), timeline, workstation.cache().resolve("screenshots"), viewer, Duration.ZERO);
    }

    private final class Page implements AppUi {

        private String page = "Work";

        private final Set<String> picked = new HashSet<>();

        private boolean onlyRunning;

        private boolean deputy;

        private boolean inTokens;

        /** The window moves the focus only with its next picture. */
        private boolean tabbed;

        private boolean onSwitch;

        private Point pointer = new Point();

        private final List<Element> shown = new ArrayList<>();

        @Override
        public List<Element> elements() {
            shown.clear();
            for (final String entry : List.of("Work", "Needs you")) {
                button(entry + "\n" + entry);
            }
            final String plans = planner.isReleased() ? "1" : "0";
            button("Plans, " + plans + " plans\nPlans\n" + plans);
            add("heading", page.equals("Needs you") ? page : "Work", "");
            switch (page) {
                case "Work" -> button("New work");
                case "Plans" -> {
                    button("+ New plan");
                    shown.add(new Element("panel", "Running", "", new Rectangle(0, shown.size() * HEIGHT, WIDE, HEIGHT),
                            Set.of(Element.CLICKABLE)));
                    if (!onlyRunning) {
                        button("Open");
                    }
                    if (planner.isReleased()) {
                        add("panel", "Running", "");
                        button("Open");
                    }
                    if (looksBeforeList > 0) {
                        looksBeforeList--;
                    } else {
                        add("panel", "Read from the planner of this machine · just now", "");
                    }
                }
                case "projects" -> {
                    add("panel", "deputy-journey", "");
                    add("panel", "another", "");
                }
                case "empty draft" -> button("Add stories and issues");
                case "stories" -> {
                    add("check box", "Pick the ready issues of " + board.id("Greet politely"), "");
                    add("check box", "Pick the ready issues of " + board.id("Say goodbye politely"), "");
                    if (!picked.isEmpty()) {
                        button("Add " + picked.size() + " issues");
                    }
                }
                case "draft" -> button("Open analysis");
                case "new analysis" -> button("Start analysis");
                case "analysis" -> {
                    if (System.nanoTime() - analysisAsked >= analysisStart.toNanos()) {
                        add("panel", "Analysis running", "");
                        button("Accept analysis");
                    }
                }
                case "accept" -> button("Yes, accept 2 points");
                case "accepted" -> {
                    add("panel", "Accepted. The accepted points are written into the issues, and the agents have ended.", "");
                    button("View the whole plan");
                }
                case "analyzed draft" -> button("Release");
                case "release" -> {
                    add("panel", "You release", "");
                    add("text", "", "20,000,000");
                    onSwitch |= tabbed;
                    shown.add(new Element("toggle button", deputy ? "Deputy on" : "Deputy off", "",
                            new Rectangle(0, shown.size() * HEIGHT, WIDE, HEIGHT), onSwitch ? Set.of("focused") : Set.of()));
                    button("Release");
                }
                case "released" -> add("panel", "Released into the plan " + StandInPlanner.PLAN + ", which runs beside the other plans.", "");
                case "refused" -> add("panel", "The draft was not released: it changed meanwhile.", "");
                case "Needs you" -> {
                    if (!faults.contains(Fault.NO_QUESTION)) {
                        add("panel", board.id("Say Good night") + " — Say Good night needs you", "");
                        add("panel", "Needs you · deputy-journey · porelo-planner\n" + board.id("Say goodbye politely") + " — Say goodbye politely\n"
                                + "its task was stopped on a report of the deputy", "");
                    }
                }
                case "plan" -> add("panel", "Since 1:16 PM 1 task stopped\nUnfold", "");
                case "report" -> {
                    shown.add(new Element("panel", "Tasks stopped", "", new Rectangle(WIDE, shown.size() * HEIGHT, WIDE, HEIGHT), Set.of()));
                    final int y = shown.size() * HEIGHT;
                    final String issue = faults.contains(Fault.OTHER_ISSUE) ? board.id("Greet politely") + " · " + board.id("Greet with Good day")
                            : board.id("Say goodbye politely") + " · " + board.id("Say Good night");
                    final String reason = faults.contains(Fault.OTHER_REASON) ? "It broke a rule." : ReadPlanReport.REASON;
                    // The menu beside it reaches as far down.
                    shown.add(new Element("button", "Tasks\nTasks\n8", "", new Rectangle(0, y + 1, WIDE, HEIGHT), Set.of()));
                    int x = WIDE;
                    for (final String part : List.of("1:20 PM", issue, "Task (deputy)", reason)) {
                        shown.add(new Element("panel", part, "", new Rectangle(x, y, HEIGHT, HEIGHT), Set.of()));
                        x += HEIGHT;
                    }
                    shown.add(new Element("panel", "Decisions", "", new Rectangle(WIDE, y + HEIGHT, WIDE, HEIGHT), Set.of()));
                    shown.add(new Element("panel", "a decision", "", new Rectangle(WIDE, y + 2 * HEIGHT, HEIGHT, HEIGHT), Set.of()));
                }
                default -> throw new IllegalStateException(page);
            }
            return List.copyOf(shown);
        }

        private void button(String label) {
            shown.add(new Element("button", label, "", new Rectangle(0, shown.size() * HEIGHT, WIDE, HEIGHT),
                    Set.of(Element.CLICKABLE)));
        }

        private void add(String role, String label, String value) {
            shown.add(new Element(role, label, value, new Rectangle(0, shown.size() * HEIGHT, WIDE, HEIGHT), Set.of()));
        }

        @Override
        public void pointAt(Point point) {
            pointer = point;
        }

        @Override
        public void click() throws IOException {
            final Element element = elements().stream().filter(each -> each.bounds().contains(pointer)).findFirst().orElseThrow();
            inTokens = element.role().equals("text");
            final String label = element.label();
            if (element.role().equals("check box")) {
                picked.add(label);
            } else if (label.startsWith("Plans, ")) {
                page = "Plans";
            } else if (label.matches("Add [0-9]+ issues")) {
                planner.makeDraft();
                page = "draft";
            } else if (label.startsWith("Since ")) {
                page = "report";
                leaveUnanswered(Fault.UNANSWERED_AT_REPORT);
            } else {
                open(label);
            }
        }

        private void leaveUnanswered(Fault fault) throws IOException {
            if (faults.contains(fault)) {
                Files.writeString(workstation.cache().resolve("simulated-model/results/missing.json"),
                        "{\"message\":\"" + UNANSWERED + "\"}");
            }
        }

        private void open(String label) throws IOException {
            switch (label) {
                case "Needs you\nNeeds you" -> {
                    page = "Needs you";
                    leaveUnanswered(Fault.UNANSWERED_AT_QUESTION);
                }
                case "+ New plan" -> {
                    if (looksBeforeList == 0) {
                        page = severalProjects ? "projects" : "empty draft";
                    }
                }
                case "deputy-journey" -> page = "empty draft";
                case "Add stories and issues" -> page = "stories";
                case "Open analysis" -> page = "new analysis";
                case "Start analysis" -> {
                    planner.analyze();
                    analysisAsked = System.nanoTime();
                    page = "analysis";
                }
                case "Accept analysis" -> page = "accept";
                case "Yes, accept 2 points" -> {
                    planner.accept();
                    page = "accepted";
                }
                case "View the whole plan" -> page = "analyzed draft";
                case "Release" -> release();
                case "Running" -> onlyRunning = true;
                case "Open" -> page = "plan";
                default -> {
                    // A click beside something changes nothing, as on the switch for the deputy.
                }
            }
        }

        private void release() throws IOException {
            if (page.equals("analyzed draft")) {
                page = "release";
            } else if (faults.contains(Fault.REFUSED)) {
                page = "refused";
            } else {
                planner.release(deputy);
                page = "released";
            }
        }

        @Override
        public void press(String keys) {
            if (keys.equals("Tab")) {
                tabbed = inTokens;
            } else if (keys.equals("space") && onSwitch) {
                deputy = !deputy;
            }
        }

        @Override
        public void type(String text) {
            throw new IllegalStateException("Nothing is typed here");
        }

        @Override
        public void paste(String text) {
            type(text);
        }

        @Override
        public void turnWheel(int steps) {
            // Every page fits.
        }

        @Override
        public void screenshot(Path file) throws IOException {
            Files.writeString(file, "picture");
        }

        @Override
        public void close() {
            // Nothing runs.
        }
    }
}
