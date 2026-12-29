package org.fuin.porelo.journeys;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import org.fuin.provewalk.surface.intellij.Ide;
import org.fuin.provewalk.surface.intellij.IdeFailedException;
import org.fuin.provewalk.surface.intellij.Row;

/** The tab in Porelo's part of the IDE where comments wait that an agent has not been allowed to send. */
final class HeldTab {

    /** Opens the tab. */
    static final String SHOW = "Porelo.ShowHeld";

    static final String CLOSE_EDITORS = "CloseAllEditors";

    static final String TREE = "porelo.held.tree";

    static final String FACTS = "porelo.held.facts";

    static final String TEXT = "porelo.held.text";

    static final String STATE = "porelo.held.state";

    /** Names the file whose code stands beside the comment. */
    static final String CODE_FILE = "porelo.heldCode.file";

    /** The file before and after the change, with the lines of the comment in yellow. */
    static final String CODE = "porelo.heldCode.diff";

    static final String EDIT = "porelo.held.edit";

    static final String SAVE = "porelo.held.save";

    static final String RELEASE = "porelo.held.release";

    static final String REFUSE = "porelo.held.refuse";

    /** Sending a comment to the forge took about a second. The rest is for a slow connection. */
    private static final Duration LIMIT = Duration.ofSeconds(60);

    /** How much of the first line of a comment its row shows. */
    private static final int SHOWN = 80;

    /** How a row says that the comment was released, but the forge did not take it. */
    private static final String NOT_DELIVERED = "not delivered";

    private final Ide ide;

    private final Path checkout;

    /** How the row of a comment begins, such as {@code Invoice.java:9}. A reply has no place. */
    private static final Pattern PLACE = Pattern.compile("^[^/]+:\\d+( \\(old\\))?\\s");

    /** Whether code stands beside the comments. */
    private boolean showsCode;

    HeldTab(Ide ide, Path checkout) {
        this.ide = ide;
        this.checkout = checkout;
    }

    /** Opens the tab. The editor keeps its place beside it. */
    void open() throws Exception {
        ide.invokeAction(SHOW);
        ide.await(TREE, LIMIT);
    }

    /** Puts the code away. */
    void closeCode() throws Exception {
        if (showsCode) {
            ide.invokeAction(CLOSE_EDITORS);
            showsCode = false;
        }
    }

    /** Reads every comment. */
    void read(List<HeldComment> comments) throws Exception {
        for (final HeldComment comment : comments) {
            choose(comment);
            ide.read();
        }
        ide.screenshot("held-comments");
    }

    /** How many comments the tab lists. */
    int size() throws Exception {
        return (int) ide.rows(TREE).stream().filter(HeldTab::isComment).count();
    }

    /** Replaces the text of a comment. It still waits. */
    void reword(HeldComment comment, String text) throws Exception {
        choose(comment);
        ide.click(EDIT, LIMIT);
        ide.await(SAVE, LIMIT);
        ide.fill(TEXT, text, LIMIT);
        ide.read();
        ide.click(SAVE, LIMIT);
        awaitState("Saved", comment);
        ide.screenshot("reworded-comment");
        ide.read();
    }

    /** Sends a comment. */
    void release(HeldComment comment) throws Exception {
        decide(comment, RELEASE, "Released");
    }

    /** Drops a comment. */
    void refuse(HeldComment comment) throws Exception {
        decide(comment, REFUSE, "Refused");
    }

    private void decide(HeldComment comment, String button, String done) throws Exception {
        choose(comment);
        ide.click(button, LIMIT);
        awaitState(done, comment);
        ide.read();
    }

    /** The tab says what came of a decision, also if it was refused. */
    private void awaitState(String done, HeldComment comment) throws Exception {
        ide.await(STATE, LIMIT, "says \"" + done + "\" about comment " + comment.id(),
                state -> plain(state.text()).startsWith(plain(done + " item " + comment.id())));
    }

    /** Turns to a comment and the code it is about. Only what is shown then can be decided. */
    private void choose(HeldComment comment) throws IOException, IdeFailedException, InterruptedException {
        ide.clickRow(TREE, LIMIT, "the comment \"" + comment.text() + "\"", isRowOf(comment));
        ide.await(TEXT, LIMIT, "shows the comment " + comment.id(), text -> plain(text.text()).equals(plain(comment.text())));
        ide.await(FACTS, LIMIT, "names the place of the comment", facts -> plain(facts.text()).contains(plain(place(comment))));
        awaitCode(comment);
    }

    /** The plugin shows the code by itself. The pull request is checked out, so its line is the one in the checkout. */
    private void awaitCode(HeldComment comment) throws IOException, IdeFailedException, InterruptedException {
        // An agent has chosen the path. Nothing elsewhere is read, also not behind a link.
        final Path file = checkout.resolve(comment.path()).toRealPath();
        if (!file.startsWith(checkout.toRealPath())) {
            throw new IOException("The comment " + comment.id() + " is about a file outside the checkout: " + comment.path());
        }
        final String line = Files.readAllLines(file, StandardCharsets.UTF_8).get(comment.startLine() - 1);
        ide.await(CODE_FILE, LIMIT, "names " + comment.path(), name -> plain(name.text()).contains(plain(comment.path())));
        ide.await(CODE, LIMIT, "shows line " + comment.startLine() + " of " + comment.path(),
                code -> plain(code.text()).contains(plain(line)));
        showsCode = true;
    }

    private static Predicate<Row> isRowOf(HeldComment comment) {
        final String line = comment.text().lines().findFirst().orElse("");
        final String start = plain(line.codePoints().limit(SHOWN)
                .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append).toString());
        final String place = plain(comment.path().substring(comment.path().lastIndexOf('/') + 1) + ":" + comment.startLine());
        return row -> isComment(row) && (plain(row.text()).startsWith(place + start)
                || plain(row.text()).startsWith(place + plain(NOT_DELIVERED) + start));
    }

    /** The list shows the comments below the machine and the task. */
    private static boolean isComment(Row row) {
        return row.path().size() == 3 && PLACE.matcher(row.text()).find();
    }

    private static String place(HeldComment comment) {
        return "Comment on " + comment.path() + ", new side, " + (comment.startLine() == comment.endLine()
                ? "line " + comment.startLine() : "lines " + comment.startLine() + " to " + comment.endLine());
    }

    private static String plain(String text) {
        return IdeReview.unwrapped(text);
    }
}
