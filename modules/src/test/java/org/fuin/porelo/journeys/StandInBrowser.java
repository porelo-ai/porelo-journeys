package org.fuin.porelo.journeys;

import java.awt.Point;
import java.awt.Rectangle;
import java.io.IOException;
import java.lang.ProcessBuilder.Redirect;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.fuin.provewalk.core.Timeline;
import org.fuin.provewalk.display.Viewer;
import org.fuin.provewalk.surface.desktop.App;
import org.fuin.provewalk.surface.desktop.AppUi;
import org.fuin.provewalk.surface.desktop.Element;

/** Shows the comments of the stand-in for the forge as Firefox told of the page of a Forgejo 17. */
final class StandInBrowser implements BrowserProgram {

    private final Workstation workstation;

    private final StandInForge forge;

    final List<String> missing = new ArrayList<>();

    final List<URI> pages = new ArrayList<>();

    /** Whether the page leaves out what stands at the pull request. */
    boolean showsNothing;

    /** Whether the page of the repair leaves out what it adds. */
    boolean showsNoAddedLines;

    int open;

    StandInBrowser(Workstation workstation, StandInForge forge) {
        this.workstation = workstation;
        this.forge = forge;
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
    public App start(URI page, Timeline timeline, Viewer viewer) {
        open++;
        pages.add(page);
        return new App(new Page(), timeline, workstation.cache().resolve("screenshots"), viewer, Duration.ZERO);
    }

    private final class Page implements AppUi {

        private static final int HEIGHT = 10;

        private final List<Element> shown = new ArrayList<>();

        /** The changes, the conversation, or a single commit. */
        private String page = "changes";

        private Point pointer = new Point();

        @Override
        public List<Element> elements() throws IOException {
            shown.clear();
            add("link", "Conversation 0", "");
            switch (page) {
                case "changes" -> changes();
                case "conversation" -> conversation();
                default -> commit(page);
            }
            return List.copyOf(shown);
        }

        /** What was pushed after the comment stands below it. */
        private void conversation() throws IOException {
            add("heading", "kim commented Dec 28, 2026, 01:07 PM GMT+1 This user is an owner of this repository.", "");
            final List<String> commits = git("log", "--reverse", "--format=%H", "main.." + Fault.BRANCH);
            add("link", commits.get(0).substring(0, 10), "");
            if (!showsNothing) {
                forge.comments.forEach(comment -> add("paragraph", "", comment.text().replace("\\", "")));
            }
            commits.stream().skip(1).forEach(commit -> add("link", commit.substring(0, 10)
                    + " No known key found for this signature in database", ""));
        }

        private void commit(String commit) throws IOException {
            add("link", "Show all commits", "");
            for (final String line : git("show", "--format=", commit)) {
                if (!showsNoAddedLines || !line.startsWith("+")) {
                    add("table cell", line.substring(0, Math.min(1, line.length())), "");
                    add("table cell", line.substring(Math.min(1, line.length())).strip(), "");
                }
            }
        }

        private List<String> git(String... arguments) throws IOException {
            final List<String> words = new ArrayList<>(List.of("git", "-C", forge.repository().toString()));
            words.addAll(List.of(arguments));
            return new String(new ProcessBuilder(words).redirectError(Redirect.INHERIT).start().getInputStream().readAllBytes(),
                    StandardCharsets.UTF_8).lines().toList();
        }

        private void changes() {
            add("table cell", "static int discounted(int price, int percent) {", "");
            for (final HeldComment comment : showsNothing ? List.<HeldComment>of() : forge.comments) {
                final String lines = comment.startLine() == comment.endLine() ? ""
                        : "Lines " + comment.startLine() + "-" + comment.endLine() + " ";
                add("table cell", "Alex Example " + forge.author + " commented Dec 28, 2026, 12:51 PM GMT+1 "
                        + lines + comment.text().replace("\\", "") + " Previous Next", "");
            }
        }

        private void add(String role, String label, String value) {
            shown.add(new Element(role, label, value, new Rectangle(0, shown.size() * HEIGHT, 100, HEIGHT), Set.of()));
        }

        @Override
        public void pointAt(Point point) {
            pointer = point;
        }

        @Override
        public void click() {
            final String label = shown.get(pointer.y / HEIGHT).label();
            page = label.startsWith("Conversation") ? "conversation" : label.split(" ")[0];
        }

        @Override
        public void type(String text) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void paste(String text) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void turnWheel(int steps) {
            // Everything is in view here.
        }

        @Override
        public void press(String keys) {
            throw new UnsupportedOperationException();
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
