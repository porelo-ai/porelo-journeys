package org.fuin.porelo.journeys;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Point;
import java.awt.Rectangle;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.fuin.provewalk.core.Timeline;
import org.fuin.provewalk.surface.intellij.Control;
import org.fuin.provewalk.surface.intellij.Dialog;
import org.fuin.provewalk.surface.intellij.Ide;
import org.fuin.provewalk.surface.intellij.IdeUi;
import org.fuin.provewalk.surface.intellij.Row;
import org.fuin.provewalk.display.Viewer;

/** Plays the IDE with Porelo's plugin. What it shows comes from Git, and an approval really moves the commit. */
final class StandInIde implements IdeProgram {

    /** What can go wrong. */
    enum Fault {
        /** A second question before the approval. */
        QUESTION,
        /** The list of files is not complete. */
        FILE_MISSING,
        /** The window is so small that the number of files after a directory lies beyond its edge. The IDE leaves it out. */
        SMALL_WINDOW,
        /** The dialog names a branch that nobody expects. */
        OTHER_BRANCH,
        /** The dialog names a checkout that lies beside the person's own. */
        OTHER_CHECKOUT,
        /** The approval has no effect. */
        APPROVAL_LOST,
        /** The approval works, but the run ends before anybody can see it. */
        CRASH_AFTER_APPROVAL,
        /** The approval also pushes. */
        PUSHES,
        /** The branch is shown with another commit. */
        OTHER_COMMIT
    }

    private static final String TASK = "console";

    private static final String BRANCH = "porelo/" + TASK;

    private final Workstation workstation;

    private final Git git = new Git();

    final Set<Fault> faults = new HashSet<>();

    final List<String> missing = new ArrayList<>();

    int starts;

    int approvals;

    int open;

    StandInIde(Workstation workstation) {
        this.workstation = workstation;
    }

    @Override
    public List<String> missing() {
        return missing;
    }

    @Override
    public Ide start(Path project, Timeline timeline, Viewer viewer) throws IOException {
        starts++;
        open++;
        Files.createDirectories(workstation.ide());
        Files.createDirectories(project.resolve(".idea"));
        Files.writeString(project.resolve(".git/info/exclude"), ".idea\n");
        return new Ide(new Window(project), timeline, workstation.cache().resolve("screenshots"), viewer, Duration.ZERO);
    }

    private final class Window implements IdeUi {

        private static final String FILE = "Tool.java";

        private final Path checkout;

        private boolean waiting;

        private boolean review;

        private boolean difference;

        private boolean question;

        private boolean log;

        private boolean commit;

        /** A folder of branches that is new stays closed. */
        private boolean expanded;

        /** The branches the IDE knows. It learns about others only when it is told to look. */
        private Set<String> branches;

        private String target = "";

        private Window(Path checkout) {
            this.checkout = checkout;
            branches = Set.of("main");
        }

        @Override
        public boolean isReady() {
            return true;
        }

        @Override
        public List<Dialog> dialogs() {
            if (question && faults.contains(Fault.QUESTION)) {
                return List.of(new Dialog("Unread files", Set.of("porelo.approveUnread.yes"), List.of("Approve anyway?")));
            }
            return question ? List.of(new Dialog("Approve", Set.of(IdeReview.QUESTION, IdeReview.OK), List.of())) : List.of();
        }

        @Override
        public List<Control> controls(String name) {
            return read(() -> switch (name) {
                case "IdeFrameImpl" -> shown(true, name, "");
                case IdeReview.WAITING -> shown(waiting, name, "");
                case IdeReview.REVIEW -> shown(review, name, "");
                case IdeReview.HEADER -> shown(review, name, "Work " + TASK + " " + incoming().substring(0, 12));
                case IdeReview.FILES -> shown(review, name, "");
                case IdeReview.DIFFERENCE -> shown(review, name, difference ? "first // changed by " + TASK : "Nothing to show");
                case IdeReview.APPROVE -> shown(review, name, "Approve");
                case IdeReview.QUESTION -> shown(question, name, question());
                case IdeReview.OK -> shown(question, name, "OK");
                case IdeReview.BRANCHES -> shown(log, name, "");
                case IdeReview.COMMITS -> shown(log, name, branches.contains(BRANCH) ? BRANCH : "main");
                case IdeReview.COMMIT -> shown(commit, name, faults.contains(Fault.OTHER_COMMIT) ? "0123abcd Agent"
                        : git.branch(checkout, BRANCH).orElseThrow().substring(0, 8) + " Agent");
                default -> List.of();
            });
        }

        /** For work that goes into a checkout, the dialog has no field for a branch. It names the branch in its question. */
        private String question() throws Exception {
            final boolean elsewhere = faults.contains(Fault.OTHER_CHECKOUT) || faults.contains(Fault.OTHER_BRANCH);
            // The agent writes the title of the commit, so it may name the right place while the work goes to another one.
            final String title = "Work of " + TASK + (elsewhere ? " into the checkout " + checkout + " as " + BRANCH + "?" : "");
            // The dialog is narrow and wraps a longer line. The IDE's text comes with "||" where a new line begins.
            return "Bring " + title + " || (commit " + incoming() + ") || from default / tool on This computer || into the checkout "
                    + checkout + (faults.contains(Fault.OTHER_CHECKOUT) ? ".other" : "")
                    + " as  || " + BRANCH + (faults.contains(Fault.OTHER_BRANCH) ? ".other" : "")
                    + "? || Nothing is pushed; you push it from there.";
        }

        private List<Control> shown(boolean visible, String name, String text) {
            return visible ? List.of(new Control(name, true, List.of(new Control.Text(text, new Point(1, 1))),
                    new Rectangle(0, 0, 100, 100))) : List.of();
        }

        @Override
        public List<Row> rows(String tree) {
            final List<List<String>> paths = read(() -> switch (tree) {
                case IdeReview.WAITING -> List.of(List.of("default / tool 1"),
                        List.of("default / tool 1", TASK + " Work of " + TASK + " 1m"));
                case IdeReview.FILES -> files();
                case IdeReview.BRANCHES -> branches.contains(BRANCH) && !expanded
                        ? List.of(List.of("Local"), List.of("Local", "main"), List.of("Local", "porelo"),
                                List.of("Remote", "origin", "main"))
                        : branches.contains(BRANCH)
                        ? List.of(List.of("Local"), List.of("Local", "main"), List.of("Local", "porelo"),
                                List.of("Local", "porelo", TASK), List.of("Remote", "origin", "main"))
                        : List.of(List.of("Local"), List.of("Local", "main"), List.of("Remote", "origin", "main"));
                default -> List.<List<String>>of();
            });
            final List<Row> rows = new ArrayList<>();
            paths.forEach(path -> rows.add(new Row(rows.size(), path)));
            return rows;
        }

        private List<List<String>> files() {
            final String root = "/tool\u20093 files";
            final String main = "src/main/java/com/example\u20091 file";
            final List<List<String>> files = new ArrayList<>(List.of(List.of(root), List.of(root, main),
                    List.of(root, main, FILE), List.of(root, "CHANGELOG.md")));
            if (!faults.contains(Fault.FILE_MISSING)) {
                files.add(List.of(root, "src/test/java/com/example\u20091 file", "ToolTest.java"));
            }
            return faults.contains(Fault.SMALL_WINDOW)
                    ? files.stream().map(path -> path.stream().map(part -> part.replaceAll("\u2009.*", "")).toList()).toList()
                    : files;
        }

        @Override
        public void expand(String tree) {
            expanded = true;
        }

        @Override
        public Point show(String tree, Row row) {
            target = tree + row.text();
            return new Point(50, 50);
        }

        @Override
        public void invokeAction(String id) {
            switch (id) {
                case IdeReview.SHOW_WAITING -> waiting = true;
                case IdeReview.RELOAD -> branches = read(() -> git.branchNames(checkout));
                case IdeReview.SHOW_LOG -> log = true;
                case IdeReview.HIDE_WINDOWS -> waiting = false;
                case IdeReview.MAXIMIZE -> assertThat(log).as("there is a view to enlarge").isTrue();
                default -> throw new IllegalArgumentException(id);
            }
        }

        /** Every place belongs to what was looked at last, as only the journey's own order makes sense. */
        @Override
        public void pointAt(Point point) {
            // Nobody sees the pointer.
        }

        @Override
        public void click(Point point) {
            if (question) {
                question = false;
                approve();
            } else if (target.startsWith(IdeReview.WAITING)) {
                review = true;
            } else if (target.equals(IdeReview.FILES + FILE)) {
                difference = true;
                target = "read";
                return;
            } else if (target.equals("read")) {
                question = true;
            } else if (target.startsWith(IdeReview.BRANCHES)) {
                target = "branch";
                return;
            } else if (target.equals("branch")) {
                commit = true;
            }
            if (!target.equals("read")) {
                target = "";
            }
        }

        private void approve() {
            approvals++;
            review = false;
            if (faults.contains(Fault.APPROVAL_LOST)) {
                return;
            }
            read(() -> {
                final String approved = incoming();
                WorkWithAgentJourneyTest.git(checkout, "fetch", "--quiet", workstation.mirror("tool").toString(),
                        approvedRef() + ":refs/heads/" + BRANCH);
                WorkWithAgentJourneyTest.git(workstation.mirror("tool"), "update-ref", "-d", approvedRef(), approved);
                if (faults.contains(Fault.PUSHES)) {
                    WorkWithAgentJourneyTest.git(checkout, "push", "--quiet", "origin", BRANCH);
                }
                return approved;
            });
            if (faults.remove(Fault.CRASH_AFTER_APPROVAL)) {
                throw new OutOfMemoryError("the run ends here");
            }
        }

        private String incoming() throws Exception {
            return git.ref(workstation.mirror("tool"), approvedRef()).orElseThrow();
        }

        private static String approvedRef() {
            return "refs/porelo/incoming/" + TASK;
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

    @FunctionalInterface
    private interface Reading<T> {
        T get() throws Exception;
    }

    private static <T> T read(Reading<T> reading) {
        try {
            return reading.get();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
