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
import java.util.function.Consumer;
import java.util.stream.Stream;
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
        /** The approval also moves the branch of the pull request, here and at the forge. */
        MOVES_PULL_REQUEST,
        /** The branch is shown with another commit. */
        OTHER_COMMIT,
        /** The list has a comment that Porelo does not name. */
        COMMENT_TOO_MANY,
        /** The IDE says that the new text is saved, but Porelo keeps the old one. */
        EDIT_LOST,
        /** A comment goes out with the text of the agent. */
        RELEASES_OLD_TEXT,
        /** All comments go out. */
        RELEASES_ALL,
        /** Nothing goes out, although the IDE says so. */
        RELEASE_LOST,
        /** The text goes to another comment than the chosen one. */
        EDITS_ANOTHER,
        /** The comment goes to another line of the pull request. */
        RELEASES_ELSEWHERE,
        /** Another comment than the chosen one is dropped. */
        REFUSES_ANOTHER,
        /** The IDE says that the comment was dropped, but it still waits. */
        REFUSAL_LOST,
        /** The merge has no effect. */
        MERGE_LOST,
        /** The push has no effect. */
        PUSH_LOST
    }

    private final String task;

    private final String branch;

    private final StandInHeldTab held;

    /** The file that a person opens first. */
    private final String file;

    private final Workstation workstation;

    private final Git git = new Git();

    final Set<Fault> faults = new HashSet<>();

    final List<String> missing = new ArrayList<>();

    int starts;

    int approvals;

    int open;

    StandInIde(Workstation workstation) {
        this(workstation, "console", "Tool.java", comment -> {
            throw new IllegalStateException("There are no comments");
        });
    }

    /** @param sender Brings a released comment to the pull request. */
    StandInIde(Workstation workstation, String task, String file, Consumer<HeldComment> sender) {
        this.workstation = workstation;
        this.task = task;
        this.branch = "porelo/" + task;
        this.file = file;
        this.held = new StandInHeldTab(workstation.poreloData().resolveSibling("held-" + task + ".json"), faults, sender);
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
        // The project of the pull request says itself what Git leaves out.
        if (task.equals("console")) {
            Files.writeString(project.resolve(".git/info/exclude"), ".idea\n");
        }
        Files.writeString(project.resolve(".idea/workspace.xml"), "<project/>\n");
        return new Ide(new Window(project), timeline, workstation.cache().resolve("screenshots"), viewer, Duration.ZERO);
    }

    private final class Window implements IdeUi {

        /** Where the IDE's own dialogs have their field and the button that confirms them. */
        private static final Rectangle FIELD = new Rectangle(400, 0, 100, 100);

        private static final Rectangle CONFIRM = new Rectangle(600, 0, 100, 100);

        private final Path checkout;

        private boolean waiting;

        /** An enlarged view leaves the editor nearly no room. */
        private boolean squeezed;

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

        /** The IDE's own dialog that is open. */
        private String dialog = "";

        private String merged = "";

        /** What the editor shows. */
        private String code = "";

        private Window(Path checkout) {
            this.checkout = checkout;
            branches = read(() -> git.branchNames(checkout));
        }

        @Override
        public boolean isReady() {
            return true;
        }

        @Override
        public List<Dialog> dialogs() {
            if (!dialog.isEmpty()) {
                return List.of(new Dialog(dialog, Set.of(IdeReview.MERGE_COMMAND, IdeReview.EDITOR, IdeReview.MERGE_NOW,
                        IdeReview.PUSHED_COMMITS, IdeReview.PUSH_NOW), List.of()));
            }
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
                case IdeReview.HEADER -> shown(review, name, squeezed ? "" : "Work " + task + " " + incoming().substring(0, 12));
                case IdeReview.FILES -> shown(review, name, "");
                case IdeReview.DIFFERENCE -> shown(review, name, difference ? "first // changed by " + task : "Nothing to show");
                case IdeReview.APPROVE -> shown(review, name, "Approve");
                case IdeReview.QUESTION -> shown(question, name, question());
                case IdeReview.OK -> shown(question, name, "OK");
                case IdeReview.BRANCHES -> shown(log, name, "");
                case IdeReview.COMMITS -> shown(log, name, branches.contains(branch) ? branch : "main");
                case IdeReview.COMMIT -> shown(commit, name, faults.contains(Fault.OTHER_COMMIT) ? "0123abcd Agent"
                        : git.branch(checkout, branch).orElseThrow().substring(0, 8) + " Agent");
                case IdeReview.MERGE_COMMAND -> shown(dialog.equals(IdeReview.MERGE), name, name);
                case IdeReview.EDITOR -> Stream.concat(shown(!code.isEmpty(), name, code).stream(),
                        placed(dialog.equals(IdeReview.MERGE), name, merged, FIELD).stream()).toList();
                case IdeReview.MERGE_NOW -> placed(dialog.equals(IdeReview.MERGE), name, name, CONFIRM);
                case IdeReview.PUSHED_COMMITS -> shown(dialog.equals(IdeReview.PUSH), name,
                        git.currentBranch(checkout) + " → origin : " + git.currentBranch(checkout) + "  Fix");
                case IdeReview.PUSH_NOW -> placed(dialog.equals(IdeReview.PUSH), name, "Push", CONFIRM);
                default -> held.controls(name);
            });
        }

        private List<Control> placed(boolean visible, String name, String text, Rectangle place) {
            return visible ? List.of(new Control(name, true, List.of(new Control.Text(text, place.getLocation())), place))
                    : List.of();
        }

        /** For work that goes into a checkout, the dialog has no field for a branch. It names the branch in its question. */
        private String question() throws Exception {
            final boolean elsewhere = faults.contains(Fault.OTHER_CHECKOUT) || faults.contains(Fault.OTHER_BRANCH);
            // The agent writes the title of the commit, so it may name the right place while the work goes to another one.
            final String title = "Work of " + task + (elsewhere ? " into the checkout " + checkout + " as " + branch + "?" : "");
            // The dialog is narrow and wraps a longer line. The IDE's text comes with "||" where a new line begins.
            return "Bring " + title + " || (commit " + incoming() + ") || from default / tool on This computer || into the checkout "
                    + checkout + (faults.contains(Fault.OTHER_CHECKOUT) ? ".other" : "")
                    + " as  || " + branch + (faults.contains(Fault.OTHER_BRANCH) ? ".other" : "")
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
                        List.of("default / tool 1", task + " Work of " + task + " 1m"));
                case IdeReview.FILES -> files();
                case IdeReview.BRANCHES -> branchRows();
                case HeldTab.TREE -> held.rows();
                default -> List.<List<String>>of();
            });
            final List<Row> rows = new ArrayList<>();
            paths.forEach(path -> rows.add(new Row(rows.size(), path)));
            return rows;
        }

        private List<List<String>> branchRows() {
            final List<List<String>> rows = new ArrayList<>(List.of(List.of("Local")));
            branches.stream().filter(name -> !name.equals(branch)).sorted().forEach(name -> rows.add(List.of("Local", name)));
            if (branches.contains(branch)) {
                rows.add(List.of("Local", "porelo"));
                if (expanded) {
                    rows.add(List.of("Local", "porelo", task));
                }
            }
            rows.add(List.of("Remote", "origin", "main"));
            return rows;
        }

        private List<List<String>> files() {
            if (!file.equals("Tool.java")) {
                return List.of(List.of("/tool\u20092 files"), List.of("/tool\u20092 files", "src\u20092 files"),
                        List.of("/tool\u20092 files", "src\u20092 files", file),
                        List.of("/tool\u20092 files", "src\u20092 files", "InvoiceTest.java"));
            }
            final String root = "/tool\u20093 files";
            final String main = "src/main/java/com/example\u20091 file";
            final List<List<String>> files = new ArrayList<>(List.of(List.of(root), List.of(root, main),
                    List.of(root, main, file), List.of(root, "CHANGELOG.md")));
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
            if (tree.equals(HeldTab.TREE)) {
                return held.placeOf(row);
            }
            target = tree + row.text();
            return new Point(50, 50);
        }

        @Override
        public void openDialog(String id) {
            assertThat(id).as("a dialog of the IDE").isIn(IdeReview.MERGE, IdeReview.PUSH);
            dialog = id;
        }

        @Override
        public void invokeAction(String id) {
            switch (id) {
                case IdeReview.SHOW_WAITING -> waiting = true;
                case HeldTab.SHOW -> held.open();
                case HeldTab.CLOSE_EDITORS -> code = "";
                case "$SelectAll" -> held.selectAll();
                case IdeReview.RELOAD -> branches = read(() -> git.branchNames(checkout));
                case IdeReview.SHOW_LOG -> log = true;
                case IdeReview.HIDE_WINDOWS -> {
                    waiting = false;
                    squeezed = false;
                }
                case IdeReview.MAXIMIZE -> {
                    assertThat(log).as("there is a view to enlarge").isTrue();
                    squeezed = true;
                }
                default -> throw new IllegalArgumentException(id);
            }
        }

        @Override
        public void open(Path shown, int line) throws IOException {
            assertThat(shown).as("a file of the project").startsWith(checkout);
            final List<String> lines = Files.readAllLines(shown);
            assertThat(line).as("a line of the file").isBetween(1, lines.size());
            code = String.join(" || ", lines);
        }

        /** Every place belongs to what was looked at last, as only the journey's own order makes sense. */
        @Override
        public void pointAt(Point point) {
            // Nobody sees the pointer.
        }

        @Override
        public void type(String text) {
            if (!dialog.isEmpty()) {
                merged = text;
                return;
            }
            held.type(text);
        }

        @Override
        public void click(Point point) {
            if (!dialog.isEmpty()) {
                if (CONFIRM.contains(point)) {
                    confirm();
                }
                return;
            }
            if (held.click(point)) {
                return;
            }
            if (question) {
                question = false;
                approve();
            } else if (target.startsWith(IdeReview.WAITING)) {
                review = true;
            } else if (target.equals(IdeReview.FILES + file)) {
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

        private void confirm() {
            read(() -> {
                if (dialog.equals(IdeReview.MERGE) && !faults.contains(Fault.MERGE_LOST)) {
                    WorkWithAgentJourneyTest.git(checkout, "merge", "--quiet", merged);
                } else if (dialog.equals(IdeReview.PUSH) && !faults.contains(Fault.PUSH_LOST)) {
                    WorkWithAgentJourneyTest.git(checkout, "push", "--quiet", "origin", "HEAD");
                }
                return dialog;
            });
            dialog = "";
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
                        approvedRef() + ":refs/heads/" + branch);
                WorkWithAgentJourneyTest.git(workstation.mirror("tool"), "update-ref", "-d", approvedRef(), approved);
                if (faults.contains(Fault.MOVES_PULL_REQUEST)) {
                    WorkWithAgentJourneyTest.git(checkout, "reset", "--quiet", "--hard", approved);
                    WorkWithAgentJourneyTest.git(checkout, "push", "--quiet", "origin", "HEAD");
                }
                if (faults.contains(Fault.PUSHES)) {
                    WorkWithAgentJourneyTest.git(checkout, "push", "--quiet", "origin", branch);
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

        private String approvedRef() {
            return "refs/porelo/incoming/" + task;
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
