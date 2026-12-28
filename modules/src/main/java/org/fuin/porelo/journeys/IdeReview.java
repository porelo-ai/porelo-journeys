package org.fuin.porelo.journeys;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.fuin.provewalk.core.Timeline;
import org.fuin.provewalk.display.Viewer;
import org.fuin.provewalk.surface.intellij.Ide;
import org.fuin.provewalk.surface.intellij.IdeFailedException;
import org.fuin.provewalk.surface.intellij.Row;
import org.jspecify.annotations.Nullable;

/** Reviews in the IDE. Porelo's plugin gives its controls fixed names; the views of the IDE itself have none. */
final class IdeReview implements ReviewSurface, AutoCloseable {

    /** Opens the plugin's list of waiting changes. */
    static final String SHOW_WAITING = "Porelo.ShowWaiting";

    /** Reads files again that other programs have changed. The IDE does not notice a new branch by itself. */
    static final String RELOAD = "Synchronize";

    /** Opens the IDE's own view of the commits and branches. */
    static final String SHOW_LOG = "Vcs.Show.Log";

    /** Gives the whole window to the editor, as a person does who wants to read. */
    static final String HIDE_WINDOWS = "HideAllWindows";

    /** Gives nearly the whole window to the view that is open. */
    static final String MAXIMIZE = "MaximizeToolWindow";

    static final String WAITING = "porelo.waiting.tree";

    static final String REVIEW = "porelo.review";

    static final String HEADER = "porelo.review.header";

    static final String FILES = "porelo.review.files";

    static final String DIFFERENCE = "porelo.review.diff";

    static final String APPROVE = "porelo.review.approve";

    static final String QUESTION = "porelo.approveNoBranch.question";

    static final String OK = "porelo.approveNoBranch.ok";

    static final String BRANCHES = "BranchesTreeComponent";

    static final String COMMITS = "VcsLogMainGraphTable";

    static final String COMMIT = "HashAndAuthorPanel";

    /** The IDE's editor. The field for the branch in the dialog that merges is one, too. */
    static final String EDITOR = "EditorComponentImpl";

    /** The IDE's own dialog that merges a branch. */
    static final String MERGE = "Git.Merge";

    static final String MERGE_COMMAND = "git merge";

    static final String MERGE_NOW = "Merge";

    /** The IDE's own dialog that pushes. */
    static final String PUSH = "Vcs.Push";

    static final String PUSHED_COMMITS = "PushLog";

    static final String PUSH_NOW = "MainButton";

    /** The import of the project and its indexing took 25 s on a virtual machine with 4 processors. */
    private static final Duration START_LIMIT = Duration.ofMinutes(5);

    /** Reading a change and approving it took at most 3 s. The rest is for a slow machine. */
    private static final Duration LIMIT = Duration.ofSeconds(60);

    /** How many characters of a commit the plugin shows. */
    private static final int SHORT_COMMIT = 12;

    /** What follows the name of a directory in the list of files. */
    private static final Pattern FILE_COUNT = Pattern.compile("[\\s\\u2009]+\\d+ files?$");

    private static final Pattern LINE_BREAK = Pattern.compile("\\s|\\|\\|");

    private static final Pattern HASH = Pattern.compile("[0-9a-f]{7,40}");

    private final IdeProgram program;

    private final Timeline timeline;

    private final Viewer viewer;

    private @Nullable Ide open;

    /** The tab with the waiting comments, once it was opened. */
    private @Nullable HeldTab held;

    IdeReview(IdeProgram program, Timeline timeline, Viewer viewer) {
        this.program = program;
        this.timeline = timeline;
        this.viewer = viewer;
    }

    @Override
    public void openProject(Path checkout) throws Exception {
        if (open != null) {
            throw new IllegalStateException("The IDE is already open");
        }
        final Ide ide = program.start(checkout, timeline, viewer);
        open = ide;
        ide.awaitReady(START_LIMIT);
        ide.read();
    }

    @Override
    public boolean projectIsOpen() throws Exception {
        return ide().isReady();
    }

    @Override
    public void openReview(Review review) throws Exception {
        final Ide ide = ideWith(review.checkout());
        ide.comeBack();
        ide.invokeAction(SHOW_WAITING);
        ide.await(WAITING, LIMIT);
        ide.read();
        ide.clickRow(WAITING, LIMIT, "the change of \"" + review.task() + "\"", row -> isChange(row, review));
        ide.await(REVIEW, LIMIT);
        // An enlarged list leaves the review so little room that the IDE does not show its header.
        ide.invokeAction(HIDE_WINDOWS);
        ide.await(HEADER, LIMIT, "names commit " + review.commit(),
                header -> header.text().contains(shortCommit(review)));
        ide.clickRow(FILES, LIMIT, review.file(), row -> path(row).equals(review.file()));
        ide.await(DIFFERENCE, LIMIT, "shows what the commit adds to " + review.file(),
                difference -> review.isIn(difference.text()));
        ide.screenshot("review-of-" + review.task());
        ide.read();
    }

    @Override
    public Set<String> shownFiles() throws Exception {
        final List<Row> rows = ide().rows(FILES);
        final Set<String> files = new TreeSet<>();
        for (final Row row : rows) {
            if (rows.stream().noneMatch(other -> isBelow(other, row))) {
                files.add(path(row));
            }
        }
        return files;
    }

    @Override
    public String shownDifference() throws Exception {
        return ide().await(DIFFERENCE, LIMIT).text();
    }

    /** What the dialog says is read before it is confirmed. Any other question is left unanswered. */
    @Override
    public void approve(Review review) throws Exception {
        if (open == null) {
            openReview(review);
        }
        final Ide ide = ide();
        ide.await(HEADER, LIMIT, "names commit " + review.commit(),
                header -> header.text().contains(shortCommit(review)));
        ide.click(APPROVE, LIMIT);
        final String question = ide.await(QUESTION, LIMIT, "asks about commit " + review.commit(),
                shown -> afterLast(shown.text(), "(commit ").startsWith(review.commit() + ")")).text();
        final String target = review.checkout() + " as " + Review.branch(review.task());
        if (!afterLast(unwrapped(question), unwrapped("into the checkout ")).startsWith(unwrapped(target + "?"))) {
            throw new IdeFailedException("Expected a question about " + target + " but it was \"" + question + "\"");
        }
        ide.screenshot("approval-of-" + review.task());
        ide.read();
        ide.click(OK, LIMIT);
        ide.awaitGone(OK, LIMIT);
        // It closes by itself once the change was passed on. Another question would mean that it was not.
        ide.awaitGone(REVIEW, LIMIT);
    }

    @Override
    public void lookAtBranch(Path checkout, String branch) throws Exception {
        final Ide ide = ideWith(checkout);
        if (held != null) {
            held.closeCode();
        }
        ide.invokeAction(RELOAD);
        ide.invokeAction(SHOW_LOG);
        ide.await(COMMITS, LIMIT);
        ide.invokeAction(MAXIMIZE);
        ide.unfold(BRANCHES, LIMIT, "the branch " + branch, row -> localBranch(row).equals(branch));
        ide.clickRow(BRANCHES, LIMIT, "the branch " + branch, row -> localBranch(row).equals(branch));
        // The IDE marks the newest commit of a branch with its name.
        ide.clickText(COMMITS, branch, LIMIT);
        ide.await(COMMIT, LIMIT, "names a commit", commit -> HASH.matcher(commit.text()).lookingAt());
        ide.screenshot("branch-" + branch.replace('/', '-'));
        ide.read();
    }

    @Override
    public void merge(Path checkout, String branch) throws Exception {
        final Ide ide = ideWith(checkout);
        ide.openDialog(MERGE);
        ide.await(MERGE_COMMAND, LIMIT);
        ide.fill(EDITOR, branch, LIMIT);
        ide.screenshot("merge");
        ide.read();
        ide.click(MERGE_NOW, LIMIT);
        ide.awaitGone(MERGE_NOW, LIMIT);
        ide.read();
    }

    /** The dialog says what goes where, and that is read before it is confirmed. */
    @Override
    public void push(Path checkout, String branch) throws Exception {
        final Ide ide = ideWith(checkout);
        ide.openDialog(PUSH);
        ide.await(PUSHED_COMMITS, LIMIT, "names where " + branch + " goes",
                shown -> unwrapped(shown.text()).contains(unwrapped(branch + " → origin : " + branch)));
        ide.screenshot("push");
        ide.read();
        ide.click(PUSH_NOW, LIMIT);
        ide.awaitGone(PUSH_NOW, LIMIT);
        ide.read();
    }

    @Override
    public Set<String> shownBranches() throws Exception {
        final Set<String> branches = new TreeSet<>();
        final List<Row> rows = ide().rows(BRANCHES);
        for (final Row row : rows) {
            final boolean isGroup = rows.stream().anyMatch(other -> other.path().size() > row.path().size()
                    && other.path().subList(0, row.path().size()).equals(row.path()));
            if (!isGroup && !localBranch(row).isEmpty()) {
                branches.add(localBranch(row));
            }
        }
        return branches;
    }

    @Override
    public String shownCommit() throws Exception {
        final Matcher commit = HASH.matcher(ide().await(COMMIT, LIMIT).text());
        return commit.lookingAt() ? commit.group() : "";
    }

    @Override
    public void readHeldComments(Path checkout, List<HeldComment> comments) throws Exception {
        heldTab(checkout).read(comments);
    }

    @Override
    public int shownHeldComments() throws Exception {
        if (held == null) {
            throw new IllegalStateException("The tab with the comments is not open");
        }
        return held.size();
    }

    @Override
    public void reword(Path checkout, HeldComment comment, String text) throws Exception {
        heldTab(checkout).reword(comment, text);
    }

    @Override
    public void release(Path checkout, HeldComment comment) throws Exception {
        heldTab(checkout).release(comment);
    }

    @Override
    public void refuse(Path checkout, HeldComment comment) throws Exception {
        heldTab(checkout).refuse(comment);
    }

    /** The open tab. A resumed run has none, and the person opens it again. */
    private HeldTab heldTab(Path checkout) throws Exception {
        final Ide ide = ideWith(checkout);
        if (held == null) {
            final HeldTab tab = new HeldTab(ide, checkout);
            tab.open();
            held = tab;
        }
        return held;
    }

    /** Ends the IDE, also if the run has stopped. */
    @Override
    public void close() throws Exception {
        if (open != null) {
            open.close();
            open = null;
            held = null;
        }
    }

    private Ide ide() {
        if (open == null) {
            throw new IllegalStateException("The IDE is not open");
        }
        return open;
    }

    /** The open IDE. A resumed run has none, and the person opens it again. */
    private Ide ideWith(Path checkout) throws Exception {
        if (open == null) {
            openProject(checkout);
        }
        return ide();
    }

    /** A text without its spaces and line breaks. The dialog wraps a long line, and the IDE's text has "||" there. */
    static String unwrapped(String text) {
        return LINE_BREAK.matcher(text).replaceAll("");
    }

    /** What follows the last such words. The title of the commit stands before them, and the agent chooses it. */
    private static String afterLast(String question, String words) {
        final int start = question.lastIndexOf(words);
        return start < 0 ? "" : question.substring(start + words.length());
    }

    private static String shortCommit(Review review) {
        return review.commit().substring(0, SHORT_COMMIT);
    }

    /** The list shows a task, the title of its commit, and how long it waits, below the project and repository. */
    private static boolean isChange(Row row, Review review) {
        final List<String> path = row.path();
        return path.size() > 1 && row.text().startsWith(review.task() + " ")
                && path.get(path.size() - 2).startsWith(Workstation.PROJECT + " / " + review.repository() + " ");
    }

    /** The path of a file in its repository. The list begins with the repository and joins directories with one entry. */
    private static String path(Row row) {
        final String path = String.join("/", row.path().stream().map(part -> FILE_COUNT.matcher(part).replaceAll("")).toList());
        return path.replaceFirst("^/[^/]+/", "");
    }

    /** Only a directory has rows below it. The number of files after its name is missing if it lies beyond the edge. */
    private static boolean isBelow(Row row, Row directory) {
        final int depth = directory.path().size();
        return row.path().size() > depth && row.path().subList(0, depth).equals(directory.path());
    }

    /** The name of a branch of the checkout, or empty for a row that is something else. */
    private static String localBranch(Row row) {
        return row.path().get(0).equals("Local") ? String.join("/", row.path().subList(1, row.path().size())) : "";
    }
}
