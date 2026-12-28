package org.fuin.porelo.journeys;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import org.jspecify.annotations.Nullable;

/**
 * Reads and prepares repositories at a Forgejo on this PC, without Porelo. It acts there as a colleague of the person, who
 * has an account of their own.
 */
public final class Forge {

    /** The colleague's account, which owns the repositories. */
    static final String COLLEAGUE = "kim";

    /** The person's account, in whose name Porelo writes. */
    static final String PERSON = "alex";

    /** An answer took less than a second. */
    private static final Duration LIMIT = Duration.ofSeconds(30);

    private static final int NOT_FOUND = 404;

    private static final ObjectMapper JSON = new ObjectMapper();

    private final URI address;

    private final String remotes;

    private final Path directory;

    /**
     * @param address Where the forge answers, without a slash at the end.
     * @param remotes What stands before the owner in the address that Git uses.
     * @param directory What {@code ci/start-review-forge.sh} has left: the colleague's token, also as settings for Git, and
     *     the certificate that the forge's own is signed with.
     */
    Forge(URI address, String remotes, Path directory) {
        this.address = address;
        this.remotes = remotes;
        this.directory = directory;
    }

    /** The forge on this PC. */
    static Forge of(Workstation workstation) {
        return new Forge(URI.create("https://localhost:3443"), "https://localhost:3443/",
                workstation.home().resolve(".config/porelo-journeys/forge"));
    }

    /** What a journey with the forge still needs. */
    List<String> missing() throws InterruptedException {
        final List<String> missing = new ArrayList<>();
        if (!Files.isReadable(token())) {
            missing.add("the file " + token());
        }
        try {
            require(client().send(request("/version").GET().build(), BodyHandlers.ofString()));
        } catch (IOException ex) {
            missing.add("an answer of the forge at " + address + " (" + ex + ")");
        }
        return missing;
    }

    /** Whether the colleague has a repository of this name. */
    boolean exists(String repository) throws IOException, InterruptedException {
        final HttpResponse<String> response = send("GET", at(repository), null);
        return response.statusCode() != NOT_FOUND && require(response) != null;
    }

    /** Creates an empty repository of the colleague, to which the person may write. */
    void create(String repository) throws IOException, InterruptedException {
        require(send("POST", "/user/repos", Map.of("name", repository, "default_branch", "main")));
        require(send("PUT", at(repository) + "/collaborators/" + PERSON, Map.of("permission", "write")));
    }

    /** Deletes a repository of the colleague. It may already be gone. */
    void delete(String repository) throws IOException, InterruptedException {
        final HttpResponse<String> response = send("DELETE", at(repository), null);
        if (response.statusCode() != NOT_FOUND) {
            require(response);
        }
    }

    /** The address with which Git reaches a repository. */
    String remote(String repository) {
        return remotes + COLLEAGUE + "/" + repository + ".git";
    }

    /** Settings with which Git pushes as the colleague. They are in a file, so that the token is in no command line. */
    Path gitSettings() {
        return directory.resolve(COLLEAGUE + ".gitconfig");
    }

    /** The name of the repository to which such an address leads. */
    String name(String remote) {
        return remote.replaceFirst("^.*/", "").replaceFirst("\\.git$", "");
    }

    /** The colleague opens a pull request into {@code main}. */
    void openPullRequest(String repository, String title, String text, String branch) throws IOException, InterruptedException {
        require(send("POST", at(repository) + "/pulls", Map.of("title", title, "body", text, "head", branch, "base", "main")));
    }

    /** The page that shows what the only pull request of a repository changes. */
    URI changesPage(String repository) throws IOException, InterruptedException {
        return URI.create(address + "/" + COLLEAGUE + "/" + repository + "/pulls/" + number(repository) + "/files");
    }

    /** The page that shows what has happened at the only pull request of a repository. */
    URI conversationPage(String repository) throws IOException, InterruptedException {
        return URI.create(address + "/" + COLLEAGUE + "/" + repository + "/pulls/" + number(repository));
    }

    /**
     * What stands at the only pull request of a repository. A comment at the code begins with its place, as in
     * {@link HeldComment#shown()}. One that is not from the person begins with who wrote it.
     */
    List<String> comments(String repository) throws IOException, InterruptedException {
        final String number = number(repository);
        final List<String> texts = new ArrayList<>();
        final String reviews = at(repository) + "/pulls/" + number + "/reviews";
        for (final JsonNode review : answer(reviews + "?limit=50")) {
            // A review that only carries comments at lines has no text of its own.
            if (!required(review, "body").asText().isBlank()) {
                texts.add(by(review, required(review, "body").asText()));
            }
            for (final JsonNode comment : answer(reviews + "/" + required(review, "id").asText() + "/comments")) {
                // The position is the first line in the new file. Further lines are counted, and there may be none.
                final int last = required(comment, "position").asInt() + comment.path("extra_lines_count").asInt();
                texts.add(by(comment, HeldComment.shown(required(comment, "path").asText(), last,
                        required(comment, "body").asText())));
            }
        }
        for (final JsonNode comment : answer(at(repository) + "/issues/" + number + "/comments")) {
            texts.add(by(comment, required(comment, "body").asText()));
        }
        return texts;
    }

    /** All branches with their commits. */
    Map<String, String> branches(String repository) throws IOException, InterruptedException {
        final Map<String, String> branches = new TreeMap<>();
        for (final JsonNode entry : answer(at(repository) + "/branches?limit=50")) {
            branches.put(required(entry, "name").asText(), required(required(entry, "commit"), "id").asText());
        }
        return branches;
    }

    private String number(String repository) throws IOException, InterruptedException {
        final JsonNode pullRequests = answer(at(repository) + "/pulls?state=all");
        if (pullRequests.size() != 1) {
            throw new IOException("Expected one pull request in " + repository + " but there are " + pullRequests.size());
        }
        return required(pullRequests.get(0), "number").asText();
    }

    private static String by(JsonNode entry, String text) throws IOException {
        final String author = required(required(entry, "user"), "login").asText();
        return author.equals(PERSON) ? text : "by " + author + ": " + text;
    }

    private static String at(String repository) {
        return "/repos/" + COLLEAGUE + "/" + repository;
    }

    private Path token() {
        return directory.resolve(COLLEAGUE + ".token");
    }

    private JsonNode answer(String path) throws IOException, InterruptedException {
        return JSON.readTree(require(send("GET", path, null)).body());
    }

    private HttpResponse<String> send(String method, String path, @Nullable Map<String, ?> body)
            throws IOException, InterruptedException {
        return client().send(request(path).header("Authorization", "token " + secret()).header("Content-Type", "application/json")
                .method(method, body == null ? BodyPublishers.noBody() : BodyPublishers.ofString(JSON.writeValueAsString(body)))
                .build(), BodyHandlers.ofString());
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create(address + "/api/v1" + path)).timeout(LIMIT);
    }

    /** Java does not look at what the system trusts, so the forge's certificate is given to it here. */
    private HttpClient client() throws IOException {
        final HttpClient.Builder client = HttpClient.newBuilder().connectTimeout(LIMIT);
        final Path authority = directory.resolve("ca.pem");
        if (Files.exists(authority)) {
            try (InputStream certificate = Files.newInputStream(authority)) {
                final KeyStore trusted = KeyStore.getInstance(KeyStore.getDefaultType());
                trusted.load(null, null);
                trusted.setCertificateEntry("forge", CertificateFactory.getInstance("X.509").generateCertificate(certificate));
                final TrustManagerFactory trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
                trust.init(trusted);
                final SSLContext tls = SSLContext.getInstance("TLS");
                tls.init(null, trust.getTrustManagers(), null);
                client.sslContext(tls);
            } catch (GeneralSecurityException ex) {
                throw new IOException("The certificate " + authority + " cannot be used", ex);
            }
        }
        return client.build();
    }

    /** The message for a wrong file never has its content, because it is saved with the run. */
    private String secret() throws IOException {
        final String secret = Files.readString(token()).strip();
        if (!secret.matches("[A-Za-z0-9_-]+")) {
            throw new IOException("The file " + token() + " has something else than one token");
        }
        return secret;
    }

    private static HttpResponse<String> require(HttpResponse<String> response) throws IOException {
        if (response.statusCode() / 100 != 2) {
            throw new IOException("The forge answered " + response.request().method() + " " + response.request().uri().getPath()
                    + " with " + response.statusCode() + ": " + response.body());
        }
        return response;
    }

    private static JsonNode required(JsonNode node, String field) throws IOException {
        final JsonNode value = node.get(field);
        if (value == null) {
            throw new IOException("The forge's answer has no field \"" + field + "\"");
        }
        return value;
    }
}
