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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/** Plays the few answers of a Forgejo that the journeys need. The repositories are real ones on this disk. */
final class StandInForge implements AutoCloseable {

    private static final String TOKEN = "stand-in";

    private static final ObjectMapper JSON = new ObjectMapper();

    private final Path repositories;

    private final HttpServer server;

    private final Path settings;

    final List<String> deleted = new CopyOnWriteArrayList<>();

    /** What stands at a line of the pull request. */
    final List<HeldComment> comments = new CopyOnWriteArrayList<>();

    /** In whose name Porelo writes. */
    volatile String author = Forge.PERSON;

    /** Whether the forge ever learns of what was pushed. */
    volatile boolean learnsBranches = true;

    /** The real forge knows a pushed branch only after a moment. */
    private volatile boolean knowsBranches;

    private final List<String> pullRequests = new CopyOnWriteArrayList<>();

    StandInForge(Path directory) throws IOException {
        repositories = Files.createDirectories(directory.resolve("forge").resolve(Forge.COLLEAGUE));
        settings = Files.createDirectories(directory.resolve("forge-settings"));
        Files.writeString(settings.resolve("kim.token"), TOKEN + "\n");
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", this::handle);
        server.start();
    }

    Forge reader() {
        return new Forge(URI.create("http://127.0.0.1:" + server.getAddress().getPort()),
                repositories.getParent() + "/", settings);
    }

    /** The only repository that exists. */
    Path repository() throws IOException {
        try (var files = Files.list(repositories)) {
            return files.findFirst().orElseThrow();
        }
    }

    /** Forgets the pull request of the last run. */
    void reset() {
        comments.clear();
        pullRequests.clear();
        knowsBranches = false;
    }

    private void handle(HttpExchange exchange) throws IOException {
        int status = 200;
        Object answer = "";
        try {
            final String path = exchange.getRequestURI().getPath().replaceFirst("^/api/v1", "");
            if (path.equals("/version")) {
                answer = Map.of("version", "stand-in");
            } else if (!("token " + TOKEN).equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
                status = 401;
            } else {
                final JsonNode body = JSON.readTree(exchange.getRequestBody().readAllBytes());
                answer = answer(exchange.getRequestMethod(), path, body);
                status = exchange.getRequestMethod().equals("POST") ? 201 : exchange.getRequestMethod().equals("DELETE") ? 204 : 200;
            }
        } catch (Exception ex) {
            status = 404;
            answer = Map.of("message", String.valueOf(ex.getMessage()));
        }
        final byte[] bytes = JSON.writeValueAsString(answer).getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, status == 204 ? -1 : bytes.length);
        if (status != 204) {
            exchange.getResponseBody().write(bytes);
        }
        exchange.close();
    }

    private Object answer(String method, String path, JsonNode body) throws Exception {
        if (method.equals("POST") && path.equals("/user/repos")) {
            WorkWithAgentJourneyTest.git(repositories, "init", "--quiet", "--bare", "--initial-branch", "main",
                    body.get("name").asText() + ".git");
            return Map.of();
        }
        final String[] parts = path.split("/", 5);
        final Path repository = repositories.resolve(parts[3] + ".git");
        if (!parts[2].equals(Forge.COLLEAGUE) || !Files.isDirectory(repository)) {
            throw new IllegalArgumentException("Not Found");
        }
        final String rest = parts.length > 4 ? parts[4] : "";
        return switch (method + " " + rest) {
            case "GET " -> Map.of("name", parts[3]);
            case "PUT collaborators/alex" -> "";
            case "DELETE " -> {
                deleted.add(parts[3]);
                Files.move(repository, repositories.resolveSibling(deleted.size() + "-" + repository.getFileName()));
                yield "";
            }
            case "POST pulls" -> {
                if (!knowsBranches || new Git().branch(repository, body.get("head").asText()).isEmpty()) {
                    throw new IllegalArgumentException("no such branch");
                }
                pullRequests.add(body.get("title").asText());
                yield Map.of("number", 1);
            }
            case "GET pulls" -> pullRequests.stream().map(title -> Map.of("number", 1)).toList();
            case "GET pulls/1/reviews/7/comments" -> comments.stream().map(comment -> Map.of("path", comment.path(),
                    "position", comment.startLine(), "extra_lines_count", comment.endLine() - comment.startLine(),
                    "body", comment.text(), "user", Map.of("login", author))).toList();
            case "GET issues/1/comments" -> List.of();
            // A comment at a line comes with a review that has no text.
            case "GET pulls/1/reviews" -> List.of(Map.of("id", 7, "body", "", "user", Map.of("login", author)));
            case "GET branches" -> {
                if (!knowsBranches) {
                    knowsBranches = learnsBranches;
                    yield List.of();
                }
                final List<Object> branches = new ArrayList<>();
                for (final Map.Entry<String, String> branch : new Git().branches(repository).entrySet()) {
                    final Map<String, Object> entry = new LinkedHashMap<>();
                    entry.put("name", branch.getKey().substring("refs/heads/".length()));
                    entry.put("commit", Map.of("id", branch.getValue()));
                    branches.add(entry);
                }
                yield branches;
            }
            default -> throw new IllegalArgumentException(method + " " + path);
        };
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
