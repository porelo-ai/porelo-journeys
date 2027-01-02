package org.fuin.porelo.journeys;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.jspecify.annotations.Nullable;

/** Reads the plans of this account from Porelo's planner, over the socket that the window uses as well. */
final class Planner {

    /**
     * A plan, or the draft of one.
     *
     * @param project Its project.
     * @param id Its name for the planner, which stays when a draft is released.
     * @param state {@code DRAFT}, {@code RUNNING}, or {@code ENDED}.
     */
    record Plan(String project, String id, String state) {

        boolean hasEnded() {
            return state.equals("ENDED");
        }
    }

    /**
     * What a draft holds.
     *
     * @param issues Its issues.
     * @param analysis The analysis of its stories.
     * @param checks Why it cannot be released yet.
     */
    record Draft(List<String> issues, String analysis, List<String> checks) {
    }

    /**
     * Something that has happened in a plan.
     *
     * @param kind What it was, such as {@code TASK_STOPPED}.
     * @param reason Why, such as {@code STALLED}.
     * @param maker {@code PERSON}, {@code PLANNER}, or the role of the task that caused it.
     * @param subject What it happened to.
     * @param change Everything else about it.
     */
    record Event(String kind, String reason, String maker, String subject, Map<String, String> change) {

        /** Whether it is about this issue. */
        boolean concerns(String issue) {
            return subject.equals(issue) || List.of(change.getOrDefault("issues", "").split(",")).contains(issue);
        }
    }

    /** An answer took less than a second, and up to 5 s when the planner asked GitHub. */
    private static final Duration LIMIT = Duration.ofSeconds(60);

    private static final int UNAVAILABLE = 503;

    private static final int NOT_FOUND = 404;

    private static final ObjectMapper JSON = new ObjectMapper();

    private record Answer(int status, String body) {
    }

    private final Workstation workstation;

    Planner(Workstation workstation) {
        this.workstation = workstation;
    }

    /** All plans of this account, also those that have ended. */
    List<Plan> plans() throws IOException, InterruptedException {
        final List<Plan> plans = new ArrayList<>();
        for (final JsonNode plan : required(ask("GET", "/plans", null), "plans")) {
            plans.add(new Plan(required(plan, "project").asText(), required(plan, "id").asText(), required(plan, "state").asText()));
        }
        return plans;
    }

    /** Lets the planner read the project anew. Returns whether it knows the project already. */
    boolean refresh(String project) throws IOException, InterruptedException {
        final Answer answer = send("POST", project(project) + "/refresh", null);
        if (isNotYet(answer)) {
            return false;
        }
        require("POST refresh", answer);
        return true;
    }

    /** The issues that a plan could take, each followed by what is in its way. Nothing while the planner still reads them. */
    List<String> candidates(String project) throws IOException, InterruptedException {
        final Answer answer = send("GET", project(project) + "/plan-candidates", null);
        final List<String> candidates = new ArrayList<>();
        if (!isNotYet(answer)) {
            for (final JsonNode candidate : required(require("GET plan-candidates", answer), "candidates")) {
                final StringBuilder text = new StringBuilder(required(candidate, "issue").asText());
                required(candidate, "reasons").forEach(reason -> text.append(' ').append(reason.path("kind").asText()));
                candidates.add(text.toString());
            }
        }
        return candidates.stream().sorted().toList();
    }

    Draft draft(Plan plan) throws IOException, InterruptedException {
        final JsonNode draft = ask("GET", plan(plan) + "/draft", null);
        final List<String> issues = new ArrayList<>();
        required(draft, "issues").forEach(issue -> issues.add(issue.path("issue").asText()));
        final List<String> checks = new ArrayList<>();
        required(draft, "checks").forEach(check -> checks.add(check.path("kind").asText() + " " + check.path("issue").asText()));
        return new Draft(issues.stream().sorted().toList(), draft.path("draftAnalysis").asText(), checks);
    }

    /** Whether the person has switched the deputy of a plan on. */
    boolean hasDeputy(Plan plan) throws IOException, InterruptedException {
        boolean on = false;
        for (final JsonNode each : required(required(ask("GET", plan(plan), null), "deputy"), "switches")) {
            on = required(each, "on").asBoolean();
        }
        return on;
    }

    /** What an analysis says of itself: {@code RUNNING} until it is {@code READY}, then {@code ACCEPTED}. */
    String analysis(String project, String analysis) throws IOException, InterruptedException {
        final JsonNode answer = ask("GET", project(project) + "/analyses/" + analysis, null);
        final String state = required(answer, "state").asText();
        return state.equals("RUNNING") && answer.path("standing").asText().equals("READY") ? "READY" : state;
    }

    /** The issues for which an analysis holds a plan. */
    List<String> analyzed(String project, String analysis) throws IOException, InterruptedException {
        final List<String> issues = new ArrayList<>();
        for (final JsonNode point : required(ask("GET", project(project) + "/analyses/" + analysis, null), "points")) {
            issues.add(point.path("issue").asText());
        }
        return issues.stream().sorted().toList();
    }

    /** Everything that has happened in a plan but the changes of its forecast. */
    List<Event> events(Plan plan) throws IOException, InterruptedException {
        final List<Event> events = new ArrayList<>();
        final long end = System.nanoTime() + LIMIT.toNanos();
        long since = 1;
        while (since > 0) {
            final JsonNode page = ask("GET", plan(plan) + "/events?since=" + since, null);
            for (final JsonNode event : required(page, "events")) {
                if (!required(event, "kind").asText().equals("PLACED")) {
                    events.add(event(event));
                }
            }
            // The last page names no next one.
            final long next = page.path("next").asLong();
            if (next > 0 && (next <= since || System.nanoTime() > end)) {
                throw new IOException("The planner does not come to the last page of its events: after " + since + " it names " + next);
            }
            since = next;
        }
        return events;
    }

    private static Event event(JsonNode event) throws IOException {
        final Map<String, String> change = new TreeMap<>();
        required(event, "change").properties().forEach(each -> change.put(each.getKey(), each.getValue().asText()));
        final JsonNode maker = required(event, "maker");
        return new Event(required(event, "kind").asText(), required(required(event, "reason"), "code").asText(),
                maker.path("role").asText(required(maker, "kind").asText()), event.path("subject").asText(), change);
    }

    /**
     * What has happened in each story of a plan, without anything that differs between two runs. Stories run side by side, so
     * each has a line of its own.
     *
     * @param plan The plan.
     * @param titles The titles of the stories by their names in this run.
     */
    List<String> course(Plan plan, Map<String, String> titles) throws IOException, InterruptedException {
        final Map<String, List<String>> stories = new TreeMap<>();
        for (final Event event : events(plan)) {
            stories.computeIfAbsent(titles.getOrDefault(event.change().getOrDefault("story", ""), "plan"), story -> new ArrayList<>())
                    .add(event.kind() + " " + event.reason() + " " + event.maker());
        }
        return stories.entrySet().stream().map(story -> story.getKey() + ": " + String.join(", ", story.getValue())).toList();
    }

    /**
     * Ends the plans of a project, deletes its drafts, and stops the work on its stories. Before the planner knows the project
     * there is nothing to end.
     */
    void end(String project, List<String> stories) throws IOException, InterruptedException {
        for (final Plan plan : plans()) {
            if (plan.project().equals(project) && plan.state().equals("RUNNING")) {
                ask("POST", plan(plan) + "/end", Map.of("seen", Map.of("revision",
                        Long.valueOf(required(ask("GET", plan(plan), null), "revision").asLong()))));
            } else if (plan.project().equals(project) && plan.state().equals("DRAFT")) {
                ask("DELETE", plan(plan) + "/draft?seen="
                        + required(ask("GET", plan(plan) + "/draft", null), "revision").asLong(), null);
            }
        }
        for (final String story : stories) {
            // A story without work has nothing to stop.
            send("POST", project(project) + "/stories/" + story.replace("#", "%23") + "/work/stop", Map.of());
        }
    }

    private JsonNode ask(String method, String path, @Nullable Map<String, ?> body) throws IOException, InterruptedException {
        return require(method + " " + path, send(method, path, body));
    }

    /** The planner has not read the project yet. */
    private static boolean isNotYet(Answer answer) {
        return answer.status() == UNAVAILABLE || answer.status() == NOT_FOUND;
    }

    private static JsonNode require(String question, Answer answer) throws IOException {
        if (answer.status() / 100 != 2) {
            throw new IOException("The planner answered " + question + " with " + answer.status() + ": " + answer.body());
        }
        return answer.body().isEmpty() ? JSON.createObjectNode() : JSON.readTree(answer.body());
    }

    private Answer send(String method, String path, @Nullable Map<String, ?> body) throws IOException, InterruptedException {
        final byte[] content = body == null ? new byte[0] : JSON.writeValueAsBytes(body);
        final Map<String, String> headers = new LinkedHashMap<>(Map.of("Host", "localhost", "Connection", "close",
                "Content-Length", Integer.toString(content.length), "Content-Type", "application/json"));
        final StringBuilder head = new StringBuilder(method + " " + path + " HTTP/1.1\r\n");
        headers.forEach((name, value) -> head.append(name).append(": ").append(value).append("\r\n"));
        try (SocketChannel channel = SocketChannel.open(StandardProtocolFamily.UNIX)) {
            final FutureTask<Answer> answer = new FutureTask<>(() -> {
                channel.connect(UnixDomainSocketAddress.of(workstation.runtime().resolve("porelo-planner/planner.sock")));
                final ByteBuffer question = ByteBuffer.wrap(concat((head + "\r\n").getBytes(StandardCharsets.UTF_8), content));
                while (question.hasRemaining()) {
                    channel.write(question);
                }
                return read(Channels.newInputStream(channel).readAllBytes());
            });
            Thread.ofVirtual().start(answer);
            return answer.get(LIMIT.toSeconds(), TimeUnit.SECONDS);
        } catch (ExecutionException | TimeoutException ex) {
            throw new IOException("The planner does not answer " + method + " " + path, ex);
        }
    }

    /** The planner sends a long answer in parts, each after its length. */
    private static Answer read(byte[] answer) throws IOException {
        // One character for each byte, so that a length counts characters as well.
        final String text = new String(answer, StandardCharsets.ISO_8859_1);
        final int end = text.indexOf("\r\n\r\n");
        if (end < 0 || !text.startsWith("HTTP/1.1 ")) {
            throw new IOException("This is no answer of the planner: " + text);
        }
        final String head = text.substring(0, end).toLowerCase(Locale.ROOT);
        final String body = text.substring(end + 4);
        return new Answer(Integer.parseInt(text.substring(9, 12)), new String((head.contains("\r\ntransfer-encoding: chunked")
                ? joined(body) : body).getBytes(StandardCharsets.ISO_8859_1), StandardCharsets.UTF_8));
    }

    private static String joined(String parts) throws IOException {
        final StringBuilder whole = new StringBuilder();
        int start = 0;
        while (true) {
            final int line = parts.indexOf("\r\n", start);
            final int length = line < 0 ? -1 : Integer.parseInt(parts.substring(start, line), 16);
            if (length < 0 || line + 2 + length > parts.length()) {
                throw new IOException("The planner's answer ends too early");
            }
            if (length == 0) {
                return whole.toString();
            }
            whole.append(parts, line + 2, line + 2 + length);
            start = line + 2 + length + 2;
        }
    }

    private static byte[] concat(byte[] first, byte[] second) {
        return ByteBuffer.allocate(first.length + second.length).put(first).put(second).array();
    }

    private static String project(String project) {
        return "/projects/" + project;
    }

    private static String plan(Plan plan) {
        return project(plan.project()) + "/plans/" + plan.id();
    }

    private static JsonNode required(JsonNode node, String field) throws IOException {
        final JsonNode value = node.get(field);
        if (value == null) {
            throw new IOException("The planner's answer has no field \"" + field + "\"");
        }
        return value;
    }
}
