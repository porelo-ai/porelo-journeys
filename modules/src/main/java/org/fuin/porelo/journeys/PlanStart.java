package org.fuin.porelo.journeys;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/**
 * How a project with stories to plan begins. It lies beside the modules in a directory with the name of the project.
 *
 * @param project Name of the project in Porelo.
 * @param files What files of its repositories say.
 * @param issues The issues that each run makes. A story comes before its issues.
 */
record PlanStart(@JsonProperty(required = true) String project, @JsonProperty(required = true) List<File> files,
        @JsonProperty(required = true) List<Issue> issues) {

    /**
     * A file of a repository.
     *
     * @param repository Name of the repository.
     * @param path Where it lies there.
     * @param resource The file beside this one that has its content, if not {@code text} says it.
     * @param text Its content.
     */
    record File(@JsonProperty(required = true) String repository, @JsonProperty(required = true) String path,
            @Nullable String resource, @Nullable String text) {
    }

    /**
     * A story, or an issue of one. Each run makes it new, so it has no number here.
     *
     * @param title Its title, which no other one has.
     * @param repository The repository in which it is made.
     * @param story Title of the story it belongs to, which comes before it. A story has none.
     * @param text Its text.
     * @param fields What the GitHub project says about it. Every other field that Porelo writes is empty.
     * @param landed The file that its work changes, as it is on the work's own branch at the forge once the work has landed.
     *        Only an issue whose work lands has one.
     */
    record Issue(@JsonProperty(required = true) String title, @JsonProperty(required = true) String repository,
            @Nullable String story, @JsonProperty(required = true) String text,
            @JsonProperty(required = true) Map<String, String> fields, @Nullable File landed) {
    }

    private static final ObjectMapper YAML = new YAMLMapper();

    static PlanStart of(String project) throws IOException {
        return YAML.readValue(resource(project, "board.yml"), PlanStart.class);
    }

    /** What a file says for the owner of the repositories and the address of the GitHub project. */
    String content(File file, String owner, String board) throws IOException {
        final String content = file.text() != null ? file.text()
                : resource(project, file.resource() != null ? file.resource() : file.path());
        return content.replace("@OWNER@", owner).replace("@BOARD@", board);
    }

    /** The issue with this title. */
    Issue issue(String title) {
        return only(issue -> issue.title().equals(title), title);
    }

    /** The only issue of a story. */
    Issue issueOf(String story) {
        return only(issue -> story.equals(issue.story()), "an issue of " + story);
    }

    private Issue only(Predicate<Issue> wanted, String what) {
        final List<Issue> found = issues.stream().filter(wanted).toList();
        if (found.size() != 1) {
            throw new IllegalArgumentException("The project has " + found.size() + " times \"" + what + "\"");
        }
        return found.get(0);
    }

    private static String resource(String project, String name) throws IOException {
        try (InputStream content = PlanStart.class.getResourceAsStream(project + "/" + name)) {
            if (content == null) {
                throw new IllegalArgumentException("There is no " + name + " for the project \"" + project + "\"");
            }
            return new String(content.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
