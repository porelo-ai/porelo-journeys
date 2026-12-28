package org.fuin.porelo.journeys;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.function.Predicate;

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

    /** Where the editor stands. */
    private String shown = "";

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
        if (!shown.isEmpty()) {
            ide.invokeAction(CLOSE_EDITORS);
            shown = "";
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
        showCode(comment);
    }

    private void showCode(HeldComment comment) throws IOException, IdeFailedException, InterruptedException {
        final String place = comment.path() + ":" + comment.startLine();
        if (shown.equals(place)) {
            return;
        }
        // An agent has chosen the path. What lies elsewhere, also behind a link, must not reach a picture.
        final Path file = checkout.resolve(comment.path()).toRealPath();
        if (!file.startsWith(checkout.toRealPath())) {
            throw new IOException("The comment " + comment.id() + " is about a file outside the checkout: " + comment.path());
        }
        final String line = Files.readAllLines(file, StandardCharsets.UTF_8).get(comment.startLine() - 1);
        ide.open(file, comment.startLine());
        ide.await(IdeReview.EDITOR, LIMIT, "shows " + place, editor -> plain(editor.text()).contains(plain(line)));
        shown = place;
    }

    private static Predicate<Row> isRowOf(HeldComment comment) {
        final String line = comment.text().lines().findFirst().orElse("");
        final String start = plain(line.codePoints().limit(SHOWN)
                .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append).toString());
        return row -> isComment(row) && plain(row.text()).replaceFirst("^comment(" + plain(NOT_DELIVERED) + ")?", "")
                .startsWith(start);
    }

    /** The list shows the comments below the machine and the task. */
    private static boolean isComment(Row row) {
        return row.path().size() == 3 && row.text().startsWith("comment");
    }

    private static String place(HeldComment comment) {
        return "Comment on " + comment.path() + ", new side, " + (comment.startLine() == comment.endLine()
                ? "line " + comment.startLine() : "lines " + comment.startLine() + " to " + comment.endLine());
    }

    private static String plain(String text) {
        return IdeReview.unwrapped(text);
    }
}
