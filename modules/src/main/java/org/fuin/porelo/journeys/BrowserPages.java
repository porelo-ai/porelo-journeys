package org.fuin.porelo.journeys;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import org.fuin.provewalk.core.Timeline;
import org.fuin.provewalk.display.Viewer;
import org.fuin.provewalk.surface.desktop.App;
import org.fuin.provewalk.surface.desktop.AppFailedException;
import org.fuin.provewalk.surface.desktop.Element;
import org.jspecify.annotations.Nullable;

/** Looks at the pages of a Forgejo in a browser, as somebody who is not signed in. */
final class BrowserPages implements BrowserSurface, AutoCloseable {

    /** The list of comments, which is shown on every page of a pull request. */
    static final String CONVERSATION = "Conversation ";

    /** The row of the table with the code in which a comment stands: author, time, lines, and text. */
    private static final Pattern COMMENT = Pattern.compile("(?:.* )?(\\S+) commented .*? \\d\\d?:\\d\\d(?: [AP]M)?"
            + "(?: (?:GMT|UTC)\\S*)? (?:Lines? [\\d-]+ )?(.*?)(?: Previous Next)?");

    /** Leads from the changes of one commit to those of all. */
    static final String ALL_COMMITS = "Show all commits";

    static final String LINK = "link";

    static final String CELL = "table cell";

    static final String PARAGRAPH = "paragraph";

    /** How many characters of a commit the forge shows. A comment that names one shows fewer. */
    private static final int SHOWN = 10;

    /** Brings what is of interest into the window. The pages begin with the title and the description. */
    private static final int STEPS_DOWN = 5;

    private static final Duration LOOK = Duration.ofSeconds(3);

    private static final long LOOK_AGAIN_MILLIS = 200;

    private final BrowserProgram program;

    private final Timeline timeline;

    private final Viewer viewer;

    private @Nullable App open;

    BrowserPages(BrowserProgram program, Timeline timeline, Viewer viewer) {
        this.program = program;
        this.timeline = timeline;
        this.viewer = viewer;
    }

    @Override
    public void lookAtChanges(URI page) throws Exception {
        close();
        final App browser = program.start(page, timeline, viewer);
        open = browser;
        browser.awaitReady("the pull request", element -> element.label().startsWith(CONVERSATION), program.limit());
        browser.read();
    }

    /** The page does not change by itself, and the forge needs a moment for a pushed commit. */
    @Override
    public void lookAtConversation(URI page, String commit) throws Exception {
        if (open == null) {
            lookAtChanges(page);
        } else {
            open.comeBack();
        }
        final App browser = browser();
        final long end = System.nanoTime() + program.limit().toNanos();
        do {
            if (System.nanoTime() > end) {
                throw new AppFailedException("The page does not show the commit " + commit + ". Screenshot: "
                        + browser.screenshot("stopped"));
            }
            browser.click("the page \"Conversation\"", element -> element.role().equals(LINK)
                    && element.label().startsWith(CONVERSATION), program.limit());
        } while (!appears(browser, commit(commit)));
        browser.turnWheel("the description", element -> element.role().equals("heading")
                && element.label().contains(" commented "), STEPS_DOWN, program.limit());
        browser.read();
        browser.screenshot("conversation");
    }

    @Override
    public boolean showsAbove(String comment, String commit) throws Exception {
        final List<Element> shown = browser().elements();
        return shown.stream().filter(element -> element.role().equals(PARAGRAPH) && element.value().strip().equals(comment))
                .anyMatch(said -> shown.stream().filter(commit(commit)).anyMatch(below -> below.bounds().y > said.bounds().y));
    }

    @Override
    public boolean showsCommit(String commit) throws Exception {
        return open != null && open.elements().stream().anyMatch(commit(commit));
    }

    @Override
    public void lookAtCommit(String commit) throws Exception {
        final App browser = browser();
        browser.click("the commit " + commit, commit(commit), program.limit());
        browser.await("the changes of the commit", element -> element.role().equals(LINK)
                && element.label().equals(ALL_COMMITS), program.limit());
        browser.turnWheel("the changes of the commit", element -> element.role().equals(LINK)
                && element.label().equals(ALL_COMMITS), STEPS_DOWN, program.limit());
        browser.read();
        browser.screenshot("repair");
    }

    /** A line of the table has the sign in the cell before the code. */
    @Override
    public List<String> shownAddedLines() throws Exception {
        final List<String> cells = browser().elements().stream().filter(element -> element.role().equals(CELL))
                .map(element -> element.label().replaceAll("\\s+", " ").strip()).toList();
        return IntStream.range(1, cells.size()).filter(at -> cells.get(at - 1).equals("+")).mapToObj(cells::get).toList();
    }

    private static boolean appears(App browser, Predicate<Element> wanted) throws Exception {
        final long end = System.nanoTime() + LOOK.toNanos();
        while (browser.elements().stream().noneMatch(wanted)) {
            if (System.nanoTime() > end) {
                return false;
            }
            Thread.sleep(LOOK_AGAIN_MILLIS);
        }
        return true;
    }

    private static Predicate<Element> commit(String commit) {
        return element -> element.role().equals(LINK) && element.label().startsWith(commit.substring(0, SHOWN));
    }

    private App browser() {
        if (open == null) {
            throw new IllegalStateException("The browser is not open");
        }
        return open;
    }

    @Override
    public List<String> shownComments() throws Exception {
        return browser().elements().stream().filter(element -> element.role().equals(CELL))
                .map(element -> COMMENT.matcher(element.label().replaceAll("\\s+", " ").strip()))
                .filter(Matcher::matches).map(found -> found.group(1) + ": " + found.group(2)).toList();
    }

    /** Ends the browser, also if the run has stopped. */
    @Override
    public void close() throws Exception {
        if (open != null) {
            open.close();
            open = null;
        }
    }
}
