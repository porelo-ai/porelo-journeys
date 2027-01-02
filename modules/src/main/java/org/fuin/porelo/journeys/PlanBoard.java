package org.fuin.porelo.journeys;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Makes the issues of a run on a GitHub project, reads them, and takes them off again, without Porelo. Which one it
 * is and the token for it come from the environment.
 */
final class PlanBoard {

    /** The address of the GitHub project. */
    static final String ADDRESS_VARIABLE = "PORELO_JOURNEYS_BOARD";

    /** A token that may read and write the GitHub project and its repositories. Porelo gets it as the person's. */
    static final String TOKEN_VARIABLE = "PORELO_JOURNEYS_BOARD_TOKEN";

    private static final Pattern ADDRESS = Pattern.compile("https://github\\.com/orgs/([A-Za-z0-9-]+)/projects/([0-9]+)");

    /** The fields that Porelo writes while it works on a plan. */
    private static final List<String> WRITTEN =
            List.of("Status", "Size", "Risk", "Worker", "Plan", "Rank", "Estimate", "Minutes", "VM minutes", "Tokens", "Stages");

    private static final Duration LIMIT = Duration.ofSeconds(30);

    /** GitHub refuses a change now and then while it still works on the one before. */
    private static final int TRIES = 5;

    private static final int NOT_FOUND = 404;

    private static final int CONFLICT = 409;

    private static final ObjectMapper JSON = new ObjectMapper();

    private static final String READ = """
            query Board($owner: String!, $number: Int!, $after: String) { organization(login: $owner) { projectV2(number: $number) { id
              fields(first: 50) { nodes { ... on ProjectV2FieldCommon { id name }
                ... on ProjectV2SingleSelectField { options { id name } } } }
              items(first: 50, after: $after) { pageInfo { hasNextPage endCursor } nodes { id content { ... on Issue { id number title body state repository { name }
                  parent { title } } }
                fieldValues(first: 30) { nodes {
                  ... on ProjectV2ItemFieldTextValue { text field { ... on ProjectV2FieldCommon { name } } }
                  ... on ProjectV2ItemFieldNumberValue { number field { ... on ProjectV2FieldCommon { name } } }
                  ... on ProjectV2ItemFieldSingleSelectValue { name field { ... on ProjectV2FieldCommon { name } } } } } } } } } }
            """;

    private static final String SET = """
            mutation SetField($project: ID!, $item: ID!, $field: ID!, $value: ProjectV2FieldValue!) {
              updateProjectV2ItemFieldValue(input: {projectId: $project, itemId: $item, fieldId: $field, value: $value}) {
                clientMutationId } }
            """;

    private static final String ADD = """
            mutation AddItem($project: ID!, $content: ID!) {
              addProjectV2ItemById(input: {projectId: $project, contentId: $content}) { item { id } } }
            """;

    private static final String TAKE_OFF = """
            mutation TakeOff($project: ID!, $item: ID!) {
              deleteProjectV2Item(input: {projectId: $project, itemId: $item}) { deletedItemId } }
            """;

    private final URI api;

    private final String address;

    private final String token;

    private final HttpClient client = HttpClient.newBuilder().connectTimeout(LIMIT).build();

    PlanBoard(URI api, String address, String token) {
        this.api = api;
        this.address = address;
        this.token = token;
    }

    /** What the environment names. */
    static PlanBoard from(Map<String, String> environment) {
        return new PlanBoard(URI.create("https://api.github.com"), environment.getOrDefault(ADDRESS_VARIABLE, "").strip(),
                environment.getOrDefault(TOKEN_VARIABLE, "").strip());
    }

    /** What the environment does not say, never what it says instead. */
    List<String> missing() {
        final List<String> missing = new ArrayList<>();
        if (!ADDRESS.matcher(address).matches()) {
            missing.add(ADDRESS_VARIABLE + " with an address such as https://github.com/orgs/<name>/projects/<number>");
        }
        if (!token.matches("[A-Za-z0-9_-]+")) {
            missing.add(TOKEN_VARIABLE + " with one token");
        }
        return missing;
    }

    /** The token that Porelo gets as the person's. */
    String token() {
        return token;
    }

    String owner() {
        return address(1);
    }

    String address() {
        return address;
    }

    /** Refuses to change anything when the environment names another GitHub project than a run has used. */
    void requireAddress(String used) {
        if (!address.equals(used)) {
            throw new IllegalStateException("The run has used " + used + ", so " + ADDRESS_VARIABLE + " must name it");
        }
    }

    /**
     * Why a run cannot begin here. Each run takes its issues off the GitHub project again and deletes the branches beside
     * {@code main}, so there must be none before.
     */
    List<String> strange(PlanStart start) throws IOException, InterruptedException {
        if (!missing().isEmpty()) {
            return missing();
        }
        final List<String> strange = new ArrayList<>();
        for (final JsonNode item : items(read())) {
            strange.add("there is already " + (item.path("content").has("repository") ? name(item.path("content")) : "a draft"));
        }
        for (final String repository : repositories(start)) {
            if (!required(answer(repository(repository)), "private").asBoolean()) {
                strange.add("the repository " + repository + " is public");
            }
            branches(repository).forEach(branch -> strange.add(repository + " has the branch " + branch));
        }
        return strange;
    }

    /** What is not as at the start, when its issues are made. */
    List<String> differences(PlanStart start) throws IOException, InterruptedException {
        final List<String> differences = new ArrayList<>();
        final Map<String, JsonNode> items = new TreeMap<>();
        for (final JsonNode item : items(read())) {
            items.put(item.path("content").path("title").asText(), item);
        }
        for (final PlanStart.Issue issue : start.issues()) {
            final JsonNode item = items.remove(issue.title());
            if (item == null) {
                differences.add("there is no \"" + issue.title() + "\"");
                continue;
            }
            final JsonNode content = required(item, "content");
            if (!required(content, "state").asText().equals("OPEN") || !required(content, "body").asText().startsWith(issue.text())) {
                differences.add(issue.title() + " is not as it was written");
            }
            if (!Objects.equals(content.path("parent").path("title").asText(null), issue.story())) {
                differences.add(issue.title() + " belongs to " + content.path("parent").path("title").asText());
            }
            final Map<String, String> values = values(item);
            for (final String field : WRITTEN) {
                if (!Objects.equals(values.get(field), issue.fields().get(field))) {
                    differences.add(issue.title() + " has " + field + " " + values.get(field));
                }
            }
        }
        items.keySet().forEach(title -> differences.add("there is also \"" + title + "\""));
        for (final PlanStart.File file : start.files()) {
            if (!content(file).map(each -> text(each).equals(expected(start, file))).orElse(false)) {
                differences.add(file.repository() + "/" + file.path() + " says something else");
            }
        }
        for (final String repository : repositories(start)) {
            branches(repository).forEach(branch -> differences.add(repository + " has the branch " + branch));
        }
        return differences;
    }

    /** Puts the files and branches of the repositories back, and writes nothing that is right already. */
    void putBack(PlanStart start) throws IOException, InterruptedException {
        for (final String repository : repositories(start)) {
            for (final String branch : branches(repository)) {
                require(send("DELETE", repository(repository) + "/git/refs/heads/" + branch, null));
            }
        }
        for (final PlanStart.File file : start.files()) {
            write(start, file);
        }
    }

    /** A name by which an issue is found again also when nobody has learned its number: where it is, and a unique mark. */
    String newName(PlanStart.Issue issue) {
        return address + " " + issue.repository() + " " + UUID.randomUUID();
    }

    /**
     * Makes an issue and puts it on the GitHub project.
     *
     * @param issue What it says.
     * @param stories The stories made before it, by their titles, as this method has named them. They are not looked up, since
     *        GitHub does not list a new one at once.
     * @param name Its {@link #newName(PlanStart.Issue) name}, whose mark its text gets where nobody sees it.
     * @return Its repository and number, as Porelo names it.
     */
    String create(PlanStart.Issue issue, Map<String, String> stories, String name) throws IOException, InterruptedException {
        final Map<String, String> body = new TreeMap<>(Map.of("title", issue.title(), "body", issue.text() + "\n\n" + mark(name)));
        if (issue.story() == null) {
            body.put("type", "Story");
        }
        final JsonNode made = JSON.readTree(require(send("POST", repository(issue.repository()) + "/issues", body)).body());
        if (issue.story() != null) {
            final String story = Objects.requireNonNull(stories.get(issue.story()), "No story was made before: " + issue.story());
            require(send("POST", repository(story.substring(0, story.indexOf('#'))) + "/issues/" + story.substring(story.indexOf('#') + 1)
                    + "/sub_issues", Map.of("sub_issue_id", Long.valueOf(required(made, "id").asLong()))));
        }
        final JsonNode board = read();
        final JsonNode item = required(required(graph(ADD, Map.of("project", required(board, "id").asText(),
                "content", required(made, "node_id").asText())), "addProjectV2ItemById"), "item");
        for (final Map.Entry<String, String> field : issue.fields().entrySet()) {
            write(board, item, field.getKey(), field.getValue());
        }
        return issue.repository() + "#" + required(made, "number").asInt();
    }

    /** Closes an issue that a run has made and takes it off the GitHub project. Either may be done already. */
    void remove(String name) throws IOException, InterruptedException {
        final String[] words = name.split(" ");
        requireAddress(words[0]);
        final String repository = repository(words[1]);
        for (final JsonNode issue : all(repository + "/issues?state=all&per_page=100")) {
            if (!issue.path("body").asText().contains(mark(name))) {
                continue;
            }
            final JsonNode board = read();
            for (final JsonNode item : items(board)) {
                if (item.path("content").path("id").asText().equals(required(issue, "node_id").asText())) {
                    graph(TAKE_OFF, Map.of("project", required(board, "id").asText(), "item", required(item, "id").asText()));
                }
            }
            if (required(issue, "state").asText().equals("open")) {
                require(send("PATCH", repository + "/issues/" + required(issue, "number").asInt(),
                        Map.of("state", "closed", "state_reason", "not_planned")));
            }
        }
    }

    /** The names of all issues on the GitHub project by their titles. One that was just put there may still be missing. */
    Map<String, String> issues() throws IOException, InterruptedException {
        final Map<String, String> issues = new TreeMap<>();
        for (final JsonNode item : items(read())) {
            issues.put(required(required(item, "content"), "title").asText(), name(item.path("content")));
        }
        return issues;
    }

    /** The names of the stories on the GitHub project, which belong to no other issue. */
    List<String> stories() throws IOException, InterruptedException {
        final List<String> stories = new ArrayList<>();
        for (final JsonNode item : items(read())) {
            if (!item.path("content").path("parent").isObject()) {
                stories.add(name(required(item, "content")));
            }
        }
        return stories;
    }

    private static String mark(String name) {
        return "<!-- journey " + name.substring(name.lastIndexOf(' ') + 1) + " -->";
    }

    /** What the GitHub project says about the state of an issue. */
    String status(String issue) throws IOException, InterruptedException {
        for (final JsonNode item : items(read())) {
            if (name(required(item, "content")).equals(issue)) {
                return values(item).getOrDefault("Status", "");
            }
        }
        return "";
    }

    /** What a file says on a branch of a repository, or nothing if it is not there. */
    private Optional<JsonNode> content(PlanStart.File file) throws IOException, InterruptedException {
        final HttpResponse<String> response = send("GET", repository(file.repository()) + "/contents/" + file.path(), null);
        return response.statusCode() == NOT_FOUND ? Optional.empty() : Optional.of(JSON.readTree(require(response).body()));
    }

    /**
     * The branches beside {@code main}, each with what a file says there. The landed work of a task has a branch of its own.
     */
    Map<String, String> landed(PlanStart.File file) throws IOException, InterruptedException {
        final Map<String, String> texts = new TreeMap<>();
        for (final String branch : branches(file.repository())) {
            texts.put(branch, text(answer(repository(file.repository()) + "/contents/" + file.path() + "?ref=" + branch)));
        }
        return texts;
    }

    private static String text(JsonNode content) {
        return new String(Base64.getMimeDecoder().decode(content.path("content").asText()), StandardCharsets.UTF_8);
    }

    private String expected(PlanStart start, PlanStart.File file) {
        try {
            return start.content(file, owner(), address);
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private void write(PlanStart start, PlanStart.File file) throws IOException, InterruptedException {
        final String text = expected(start, file);
        for (int i = 1;; i++) {
            final Optional<JsonNode> old = content(file);
            if (old.isPresent() && text(old.get()).equals(text)) {
                return;
            }
            final Map<String, String> body = new TreeMap<>(Map.of("message", "Put " + file.path() + " back", "content",
                    Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8))));
            old.ifPresent(each -> body.put("sha", each.path("sha").asText()));
            final HttpResponse<String> response = send("PUT", repository(file.repository()) + "/contents/" + file.path(), body);
            if (response.statusCode() != CONFLICT || i == TRIES) {
                require(response);
                return;
            }
            Thread.sleep(Duration.ofSeconds(i));
        }
    }

    private void write(JsonNode board, JsonNode item, String name, String wanted) throws IOException, InterruptedException {
        for (final JsonNode field : required(required(board, "fields"), "nodes")) {
            if (field.path("name").asText().equals(name)) {
                graph(SET, Map.of("project", required(board, "id").asText(), "item", required(item, "id").asText(),
                        "field", required(field, "id").asText(), "value", value(field, wanted)));
                return;
            }
        }
        throw new IOException(address + " has no field \"" + name + "\"");
    }

    private static Map<String, Object> value(JsonNode field, String wanted) throws IOException {
        if (!field.has("options")) {
            return Map.of("number", Double.valueOf(wanted));
        }
        for (final JsonNode option : field.path("options")) {
            if (option.path("name").asText().equals(wanted)) {
                return Map.of("singleSelectOptionId", required(option, "id").asText());
            }
        }
        throw new IOException("The field \"" + field.path("name").asText() + "\" cannot say \"" + wanted + "\"");
    }

    private JsonNode read() throws IOException, InterruptedException {
        final JsonNode board = read(Map.of());
        JsonNode page = required(board, "items");
        while (required(required(page, "pageInfo"), "hasNextPage").asBoolean()) {
            page = required(read(Map.of("after", required(page.path("pageInfo"), "endCursor").asText())), "items");
            ((ArrayNode) items(board)).addAll((ArrayNode) required(page, "nodes"));
        }
        return board;
    }

    private JsonNode read(Map<String, String> after) throws IOException, InterruptedException {
        final Map<String, Object> variables = new TreeMap<>(Map.of("owner", owner(), "number", Integer.valueOf(address(2))));
        variables.putAll(after);
        return required(required(graph(READ, variables), "organization"), "projectV2");
    }

    private static JsonNode items(JsonNode board) throws IOException {
        return required(required(board, "items"), "nodes");
    }

    private static String name(JsonNode issue) throws IOException {
        return required(required(issue, "repository"), "name").asText() + "#" + required(issue, "number").asInt();
    }

    private static Map<String, String> values(JsonNode item) throws IOException {
        final Map<String, String> values = new TreeMap<>();
        for (final JsonNode value : required(required(item, "fieldValues"), "nodes")) {
            final String field = value.path("field").path("name").asText();
            if (value.has("number")) {
                values.put(field, value.path("number").decimalValue().stripTrailingZeros().toPlainString());
            } else if (value.has("name") || !value.path("text").asText().isEmpty()) {
                values.put(field, value.path(value.has("name") ? "name" : "text").asText());
            }
        }
        return values;
    }

    private static List<String> repositories(PlanStart start) {
        return start.files().stream().map(PlanStart.File::repository).distinct().toList();
    }

    /** All branches but {@code main}. */
    private List<String> branches(String repository) throws IOException, InterruptedException {
        final List<String> branches = new ArrayList<>();
        for (final JsonNode branch : answer(repository(repository) + "/branches?per_page=100")) {
            if (!required(branch, "name").asText().equals("main")) {
                branches.add(required(branch, "name").asText());
            }
        }
        return branches;
    }

    private String repository(String name) {
        return "/repos/" + owner() + "/" + name;
    }

    private String address(int group) {
        final Matcher matcher = ADDRESS.matcher(address);
        if (!matcher.matches()) {
            throw new IllegalStateException(String.join(", ", missing()) + " is missing");
        }
        return matcher.group(group);
    }

    private JsonNode graph(String query, Map<String, ?> variables) throws IOException, InterruptedException {
        for (int i = 1;; i++) {
            final JsonNode answer = JSON.readTree(require(send("POST", "/graphql", Map.of("query", query, "variables", variables))).body());
            if (!answer.has("errors")) {
                return required(answer, "data");
            }
            final String errors = answer.path("errors").toString();
            if (!errors.contains("temporary conflict") || i == TRIES) {
                throw new IOException("GitHub refuses a question about " + address + ": " + errors);
            }
            Thread.sleep(Duration.ofSeconds(i));
        }
    }

    /** Everything in a list, which GitHub gives in pages. */
    private List<JsonNode> all(String path) throws IOException, InterruptedException {
        final List<JsonNode> all = new ArrayList<>();
        for (int i = 1;; i++) {
            final JsonNode page = answer(path + "&page=" + i);
            if (page.isEmpty()) {
                return all;
            }
            page.forEach(all::add);
        }
    }

    private JsonNode answer(String path) throws IOException, InterruptedException {
        return JSON.readTree(require(send("GET", path, null)).body());
    }

    private HttpResponse<String> send(String method, String path, @Nullable Map<String, ?> body)
            throws IOException, InterruptedException {
        return client.send(HttpRequest.newBuilder(URI.create(api + path)).timeout(LIMIT).header("Authorization", "Bearer " + token)
                .header("Accept", "application/vnd.github+json")
                .method(method, body == null ? BodyPublishers.noBody() : BodyPublishers.ofString(JSON.writeValueAsString(body)))
                .build(), BodyHandlers.ofString());
    }

    private static HttpResponse<String> require(HttpResponse<String> response) throws IOException {
        if (response.statusCode() / 100 != 2) {
            throw new IOException("GitHub answered " + response.request().method() + " " + response.request().uri().getPath()
                    + " with " + response.statusCode() + ": " + response.body());
        }
        return response;
    }

    private static JsonNode required(JsonNode node, String field) throws IOException {
        final JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            throw new IOException("GitHub's answer has no field \"" + field + "\"");
        }
        return value;
    }
}
