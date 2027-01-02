package org.fuin.porelo.journeys;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Plays the few answers of GitHub about a project and its repositories. It begins as an earlier run has left it. */
final class StandInBoard implements AutoCloseable {

    static final String TOKEN = "stand-in-of-a-token";

    private static final String ADDRESS = "https://github.com/orgs/example/projects/7";

    private static final int FIRST = 11;

    private static final int PAGE = 2;

    private static final List<String> NUMBERS = List.of("Rank", "Estimate", "Minutes");

    private static final List<String> OPTIONS = List.of("Backlog", "Implementing", "Review", "XS", "small", "Agent");

    private static final ObjectMapper JSON = new ObjectMapper();

    private final HttpServer server;

    /** An issue of a repository. Its number serves as its identifier, and its name as the one of its item. */
    static final class Issue {

        final String repository;

        final int number;

        final String title;

        final String body;

        final Map<String, String> fields = new ConcurrentHashMap<>();

        volatile int parent;

        volatile boolean open = true;

        volatile boolean onBoard;

        /** How many more times the project is read without it. */
        volatile int unlisted;

        Issue(String repository, int number, String title, String body) {
            this.repository = repository;
            this.number = number;
            this.title = title;
            this.body = body;
        }

        String id() {
            return repository + "#" + number;
        }
    }

    /** All issues there have ever been. Those of earlier runs have used up the first numbers. */
    final List<Issue> issues = new CopyOnWriteArrayList<>();

    /** How many more issues the forge takes before it fails. */
    volatile int takes = Integer.MAX_VALUE;

    /** How often the project is read before it lists an issue that was just put there. */
    volatile int readsBeforeListed;

    /** Whether everybody can read the repositories. */
    volatile boolean publicRepositories;

    final Map<String, String> files = new ConcurrentHashMap<>();

    final List<String> branches = new CopyOnWriteArrayList<>(List.of("main"));

    /** Every change that somebody has asked for. */
    final List<String> changes = new CopyOnWriteArrayList<>();

    StandInBoard() throws IOException {
        files.put("deputy-journey-words/greeting.txt", "Good day\n");
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", this::handle);
        server.start();
    }

    PlanBoard reader() {
        return reader(ADDRESS);
    }

    PlanBoard reader(String address) {
        return new PlanBoard(URI.create("http://127.0.0.1:" + server.getAddress().getPort()), address, TOKEN);
    }

    /** What the project says about the issue that the run has made with this title. */
    Map<String, String> fields(String title) {
        return made(title).fields;
    }

    /** The name of the issue that the run has made with this title. */
    String id(String title) {
        return made(title).id();
    }

    private Issue made(String title) {
        return issues.stream().filter(issue -> issue.onBoard && issue.title.equals(title)).findFirst().orElseThrow();
    }

    @Override
    public void close() {
        server.stop(0);
    }

    private void handle(HttpExchange exchange) throws IOException {
        int status = 200;
        String answer = "{}";
        try {
            final String path = exchange.getRequestURI().getPath();
            final JsonNode body = JSON.readTree(exchange.getRequestBody().readAllBytes());
            if (!("Bearer " + TOKEN).equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
                status = 401;
            } else {
                final Object found = path.equals("/graphql") ? Map.of("data", graph(body))
                        : page(exchange, rest(exchange.getRequestMethod(), path.substring("/repos/example/".length()) + ref(exchange), body));
                answer = JSON.writeValueAsString(found);
                status = found.equals("") ? 404 : 200;
            }
        } catch (RuntimeException ex) {
            status = 500;
            answer = "\"" + ex + "\"";
        }
        final byte[] bytes = answer.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    /** A file on another branch than {@code main} has its branch after its name. */
    private static String ref(HttpExchange exchange) {
        final String query = exchange.getRequestURI().getQuery();
        return query != null && query.startsWith("ref=") ? "@" + query.substring("ref=".length()) : "";
    }

    /** A list is given in parts, and a page after the last one is empty. */
    private static Object page(HttpExchange exchange, Object found) {
        if (!(found instanceof List<?> list)) {
            return found;
        }
        final Matcher page = Pattern.compile("[?&]page=([0-9]+)").matcher("?" + exchange.getRequestURI().getQuery());
        final int from = Math.min(list.size(), page.find() ? (Integer.parseInt(page.group(1)) - 1) * PAGE : 0);
        return list.subList(from, Math.min(list.size(), from + PAGE));
    }

    private Object rest(String method, String path, JsonNode body) {
        if (!method.equals("GET")) {
            changes.add(method + " " + path);
        }
        final int contents = path.indexOf("/contents/");
        if (contents > 0) {
            final String file = path.replace("/contents/", "/");
            if (method.equals("PUT")) {
                files.put(file, new String(Base64.getDecoder().decode(body.path("content").asText()), StandardCharsets.UTF_8));
            }
            return files.containsKey(file) ? Map.of("sha", "1", "content",
                    Base64.getMimeEncoder().encodeToString(files.get(file).getBytes(StandardCharsets.UTF_8))) : "";
        }
        if (path.endsWith("/sub_issues")) {
            issues.stream().filter(issue -> issue.number == body.path("sub_issue_id").asInt()).forEach(
                    issue -> issue.parent = Integer.parseInt(path.split("/")[2]));
        } else if (path.endsWith("/issues")) {
            final String repository = path.split("/")[0];
            if (method.equals("GET")) {
                return issues.stream().filter(issue -> issue.repository.equals(repository)).map(StandInBoard::shown).toList();
            }
            if (takes-- <= 0) {
                throw new IllegalStateException("The forge is full");
            }
            final Issue issue = new Issue(repository, FIRST + issues.size(), body.path("title").asText(), body.path("body").asText());
            issues.add(issue);
            return shown(issue);
        } else if (path.contains("/issues/")) {
            issue(path.split("/")[0], path.split("/")[2]).open = !body.path("state").asText().equals("closed");
        } else if (!path.contains("/")) {
            return Map.of("private", !publicRepositories);
        } else if (path.equals("deputy-journey-words/branches")) {
            return branches.stream().map(branch -> Map.of("name", branch)).toList();
        } else if (path.endsWith("/branches")) {
            return List.of(Map.of("name", "main"));
        } else if (path.contains("/git/refs/heads/")) {
            branches.remove(path.substring(path.indexOf("/heads/") + "/heads/".length()));
        } else {
            throw new IllegalStateException(method + " " + path);
        }
        return Map.of();
    }

    private Object graph(JsonNode question) {
        final JsonNode variables = question.path("variables");
        if (question.path("query").asText().startsWith("query Board")) {
            return Map.of("organization", Map.of("projectV2", board(variables.path("after").asInt())));
        }
        final String query = question.path("query").asText();
        if (query.startsWith("mutation AddItem")) {
            final Issue issue = issue("", variables.path("content").asText());
            issue.onBoard = true;
            issue.unlisted = readsBeforeListed;
            return Map.of("addProjectV2ItemById", Map.of("item", Map.of("id", String.valueOf(issue.number))));
        }
        final Issue issue = issue("", variables.path("item").asText());
        if (query.startsWith("mutation TakeOff")) {
            issue.onBoard = false;
        } else {
            final JsonNode value = variables.path("value");
            issue.fields.put(variables.path("field").asText(), value.has("number")
                    ? value.path("number").decimalValue().stripTrailingZeros().toPlainString()
                    : value.path("singleSelectOptionId").asText());
        }
        return Map.of();
    }

    /** The issue with this number, which no other repository has here. */
    private Issue issue(String repository, String number) {
        return issues.stream().filter(issue -> String.valueOf(issue.number).equals(number)).findFirst()
                .orElseThrow(() -> new IllegalStateException("There is no " + repository + "#" + number));
    }

    private static Map<String, Object> shown(Issue issue) {
        return Map.of("id", issue.number, "node_id", String.valueOf(issue.number), "number", issue.number, "body", issue.body,
                "state", issue.open ? "open" : "closed");
    }

    /** Names serve as identifiers here. */
    private Map<String, Object> board(int from) {
        final List<Object> names = new ArrayList<>();
        for (final String field : List.of("Status", "Size", "Risk", "Worker")) {
            names.add(Map.of("id", field, "name", field, "options",
                    OPTIONS.stream().map(option -> Map.of("id", option, "name", option)).toList()));
        }
        NUMBERS.forEach(field -> names.add(Map.of("id", field, "name", field)));
        final List<Object> items = new ArrayList<>();
        for (final Issue issue : issues.stream().filter(each -> each.onBoard).toList()) {
            if (issue.unlisted > 0) {
                issue.unlisted--;
                continue;
            }
            final Map<String, Object> content = new TreeMap<>(Map.of("id", String.valueOf(issue.number), "number", issue.number,
                    "state", issue.open ? "OPEN" : "CLOSED", "title", issue.title, "body", issue.body,
                    "repository", Map.of("name", issue.repository)));
            if (issue.parent > 0) {
                content.put("parent", Map.of("title", issue("", String.valueOf(issue.parent)).title));
            }
            final List<Object> values = new ArrayList<>();
            issue.fields.forEach((name, value) -> values.add(Map.of("field", Map.of("name", name),
                    NUMBERS.contains(name) ? "number" : "name", NUMBERS.contains(name) ? (Object) Double.valueOf(value) : value)));
            items.add(Map.of("id", String.valueOf(issue.number), "content", content, "fieldValues", Map.of("nodes", values)));
        }
        final int to = Math.min(items.size(), from + PAGE);
        return Map.of("id", "project", "fields", Map.of("nodes", names), "items", Map.of("nodes", items.subList(from, to),
                "pageInfo", Map.of("hasNextPage", to < items.size(), "endCursor", String.valueOf(to))));
    }
}
