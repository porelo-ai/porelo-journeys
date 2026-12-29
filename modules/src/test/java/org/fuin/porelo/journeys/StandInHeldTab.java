package org.fuin.porelo.journeys;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.awt.Point;
import java.awt.Rectangle;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import org.fuin.provewalk.surface.intellij.Control;
import org.fuin.provewalk.surface.intellij.Row;

/** Plays the tab with waiting comments. It reads and changes the file from which the small porelo answers. */
final class StandInHeldTab {

    private static final ObjectMapper JSON = new ObjectMapper();

    /** The buttons and the text lie beside each other, far from everything else in the IDE. */
    private static final Map<String, Integer> PLACES = Map.of(HeldTab.TEXT, 2000, HeldTab.EDIT, 2100, HeldTab.SAVE, 2200,
            HeldTab.RELEASE, 2300, HeldTab.REFUSE, 2400);

    private static final int ROWS = 1000;

    private final Path file;

    private final Set<StandInIde.Fault> faults;

    private final Consumer<HeldComment> sender;

    private Path checkout = Path.of("");

    private boolean open;

    private String chosen = "";

    private boolean editing;

    private boolean selected;

    private String text = "";

    private String state = "";

    StandInHeldTab(Path file, Set<StandInIde.Fault> faults, Consumer<HeldComment> sender) {
        this.file = file;
        this.faults = faults;
        this.sender = sender;
    }

    void open(Path project) {
        checkout = project;
        open = true;
    }

    List<List<String>> rows() {
        final List<List<String>> rows = new ArrayList<>();
        if (open) {
            final ArrayNode items = items();
            rows.add(List.of("This computer  " + items.size()));
            rows.add(List.of("This computer  " + items.size(), "porelo-default_review-1  " + items.size()));
            items.forEach(item -> rows.add(List.of("This computer  " + items.size(), "porelo-default_review-1  " + items.size(),
                    row(item) + "  " + item.get("text").asText().lines().findFirst().orElseThrow() + "  2026-01-01T00:00:00Z")));
            if (faults.contains(StandInIde.Fault.COMMENT_TOO_MANY)) {
                rows.add(List.of("This computer  3", "porelo-default_other  1", "Other.java:1  Something else  2026-01-01T00:00:00Z"));
            }
        }
        return rows;
    }

    private static String row(JsonNode item) {
        return Path.of(item.get("path").asText()).getFileName() + ":" + item.get("startLine").asInt();
    }

    /** The code of the chosen comment, as the IDE gives it back. */
    private String code() {
        try {
            return String.join(" || ", Files.readAllLines(checkout.resolve(item(chosen).get("path").asText())));
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    Point placeOf(Row row) {
        return new Point(ROWS + row.number(), 50);
    }

    List<Control> controls(String name) {
        final boolean shown = open && switch (name) {
            case HeldTab.TREE, HeldTab.FACTS, HeldTab.TEXT -> true;
            case HeldTab.STATE -> !state.isEmpty();
            case HeldTab.CODE_FILE, HeldTab.CODE -> !chosen.isEmpty();
            case HeldTab.EDIT, HeldTab.RELEASE, HeldTab.REFUSE -> !chosen.isEmpty();
            case HeldTab.SAVE -> editing;
            default -> false;
        };
        return shown ? List.of(new Control(name, !editing || name.equals(HeldTab.SAVE) || name.equals(HeldTab.TEXT),
                List.of(new Control.Text(content(name), new Point(1, 1))),
                new Rectangle(PLACES.getOrDefault(name, 3000), 0, 100, 100))) : List.of();
    }

    private String content(String name) {
        return switch (name) {
            case HeldTab.STATE -> state;
            // The IDE's text comes with "||" where a new line begins.
            case HeldTab.TEXT -> editing ? text : chosen.isEmpty() ? "" : item(chosen).get("text").asText().replaceAll("\n+", " || ");
            case HeldTab.FACTS -> chosen.isEmpty() ? "" : "Destination: somewhere || Comment on " + item(chosen).get("path").asText()
                    + ", new side, line " + item(chosen).get("startLine").asInt();
            case HeldTab.CODE_FILE -> chosen.isEmpty() ? "" : item(chosen).get("path").asText() + "   as the task read it";
            case HeldTab.CODE -> chosen.isEmpty() ? "" : code();
            default -> name;
        };
    }

    void selectAll() {
        selected = true;
    }

    void type(String typed) {
        if (editing) {
            text = selected ? typed : text + typed;
            selected = false;
        }
    }

    /** Whether the click hit something in this tab. */
    boolean click(Point point) {
        if (point.x < ROWS) {
            return false;
        }
        if (point.x < PLACES.get(HeldTab.TEXT)) {
            if (point.x >= ROWS + 2) {
                chosen = items().get(point.x - ROWS - 2).get("id").asText();
            }
            return true;
        }
        final String control = PLACES.entrySet().stream()
                .filter(place -> new Rectangle(place.getValue(), 0, 100, 100).contains(point)).findFirst().orElseThrow().getKey();
        final String id = chosen;
        switch (control) {
            case HeldTab.EDIT -> {
                editing = true;
                text = item(id).get("text").asText();
            }
            case HeldTab.SAVE -> save(id);
            case HeldTab.RELEASE -> release(id);
            case HeldTab.REFUSE -> {
                if (faults.contains(StandInIde.Fault.REFUSES_ANOTHER)) {
                    remove("a1");
                } else if (!faults.contains(StandInIde.Fault.REFUSAL_LOST)) {
                    remove(id);
                }
                state = "Refused item " + id;
            }
            default -> selected = false;
        }
        return true;
    }

    private void save(String id) {
        editing = false;
        state = "Saved item " + id;
        if (faults.contains(StandInIde.Fault.EDIT_LOST)) {
            return;
        }
        final String target = faults.contains(StandInIde.Fault.EDITS_ANOTHER) ? "a1" : id;
        final ArrayNode items = items();
        items.forEach(item -> {
            if (item.get("id").asText().equals(target)) {
                ((ObjectNode) item).put("before", item.get("text").asText()).put("text", text).put("edited", true);
            }
        });
        write(items);
    }

    private void release(String id) {
        state = "Released item " + id;
        if (faults.contains(StandInIde.Fault.RELEASES_ALL)) {
            items().forEach(item -> send(item.get("id").asText(), "text", 0));
        } else if (faults.contains(StandInIde.Fault.RELEASES_OLD_TEXT)) {
            send(id, "before", 0);
        } else if (faults.contains(StandInIde.Fault.RELEASES_ELSEWHERE)) {
            send(id, "text", 1);
        } else if (!faults.contains(StandInIde.Fault.RELEASE_LOST)) {
            send(id, "text", 0);
        }
        remove(id);
    }

    /** Porelo writes a backslash before characters that could be read as markup. */
    private void send(String id, String field, int further) {
        final ObjectNode item = item(id);
        final int line = item.get("endLine").asInt() + further;
        sender.accept(new HeldComment(id, item.get("path").asText(), line, line,
                item.get(field).asText().replace(":", "\\:"), true));
    }

    private void remove(String id) {
        final ArrayNode items = items();
        for (int i = items.size() - 1; i >= 0; i--) {
            if (items.get(i).get("id").asText().equals(id)) {
                items.remove(i);
            }
        }
        write(items);
        chosen = "";
    }

    private ObjectNode item(String id) {
        for (final var item : items()) {
            if (item.get("id").asText().equals(id)) {
                return (ObjectNode) item;
            }
        }
        throw new IllegalStateException("There is no comment " + id);
    }

    private ArrayNode items() {
        try {
            return (ArrayNode) JSON.readTree(file.toFile());
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private void write(ArrayNode items) {
        try {
            JSON.writeValue(file.toFile(), items);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
