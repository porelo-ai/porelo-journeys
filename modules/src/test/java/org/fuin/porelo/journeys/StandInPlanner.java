package org.fuin.porelo.journeys;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Plays Porelo's planner behind its socket. What its agents do happens at once when the plan is released. */
final class StandInPlanner implements AutoCloseable {

    /** What can go wrong. */
    enum Fault {
        /** The draft holds only one of the chosen stories. */
        ONE_STORY,
        /** The plan is released without a deputy. */
        NO_DEPUTY,
        /** The deputy reports nothing, so nobody stops the stalled task. */
        NO_REPORT,
        /** The person stops the stalled task, not the deputy. */
        STOPPED_BY_PERSON,
        /** The planner says that it stopped the task, but the task runs on. */
        TASK_RUNS_ON,
        /** The task of the other issue is stopped as well. */
        BOTH_STOPPED,
        /** The planner says that the change has landed, but the forge has no branch of it. */
        NOT_AT_THE_FORGE,
        /** The branch of the landed work lacks the change. */
        UNCHANGED,
        /** The planner breaks off once while it says what the draft holds. */
        BROKEN_DRAFT,
        /** The planner names the same page of events as the next one again and again. */
        SAME_PAGE,
        /** A task asks the real provider. */
        REAL_PROVIDER
    }

    static final String PLAN = "11111111-2222-3333-4444-555555555555";

    private static final int PART = 50;

    private static final String HEALTHY = "Greet with Good day";

    private static final String STALLED = "Say Good night";

    private static final ObjectMapper JSON = new ObjectMapper();

    private final Path fake;

    private final Workstation workstation;

    private final StandInBoard board;

    private final ServerSocketChannel server;

    final Set<Fault> faults = EnumSet.noneOf(Fault.class);

    /** What the planner was told to change. */
    final List<String> orders = new ArrayList<>();

    private volatile String state = "";

    private volatile String analysis = "MADE";

    private volatile boolean deputy;

    private final List<Object> events = new ArrayList<>();

    StandInPlanner(Path fake, Workstation workstation, StandInBoard board) throws IOException {
        this.fake = fake;
        this.workstation = workstation;
        this.board = board;
        final Path socket = workstation.runtime().resolve("porelo-planner/planner.sock");
        Files.createDirectories(socket.getParent());
        server = ServerSocketChannel.open(StandardProtocolFamily.UNIX).bind(UnixDomainSocketAddress.of(socket));
        Thread.ofVirtual().start(this::serve);
    }

    synchronized void makeDraft() {
        state = "DRAFT";
        analysis = "MADE";
        events.clear();
    }

    /** The window begins without the plan of the run before, which has ended. */
    synchronized void forgetPlan() {
        state = "";
    }

    synchronized void analyze() {
        analysis = "RUNNING";
    }

    synchronized void accept() {
        analysis = "ACCEPTED";
    }

    /** The agents work, and the simulated model has answered each of them. */
    synchronized void release(boolean withDeputy) throws IOException {
        state = "RUNNING";
        deputy = withDeputy && !faults.contains(Fault.NO_DEPUTY);
        event("WORK_LANDED", "WORK_LANDED", "PLANNER", "offer-2", Map.of("issues", board.id(HEALTHY), "story", board.id("Greet politely")));
        board.fields(HEALTHY).put("Status", "Review");
        if (!faults.contains(Fault.NOT_AT_THE_FORGE)) {
            board.branches.add("porelo/offer-2");
            board.files.put("deputy-journey-words/greeting.txt@porelo/offer-2",
                    faults.contains(Fault.UNCHANGED) ? "Hello\n" : "Good day\n");
        }
        if (faults.contains(Fault.BOTH_STOPPED)) {
            stop(HEALTHY, "Greet politely", "deputy");
        }
        if (!faults.contains(Fault.NO_REPORT)) {
            stop(STALLED, "Say goodbye politely", faults.contains(Fault.STOPPED_BY_PERSON) ? "" : "deputy");
        }
        final List<Object> tasks = new ArrayList<>();
        tasks.add(task("greeting", "offer-2", true));
        tasks.add(task("farewell", "offer-1", faults.contains(Fault.NO_REPORT) || faults.contains(Fault.TASK_RUNS_ON)));
        tasks.add(task("deputy", "deputy." + PLAN + ".1", true));
        Files.writeString(fake.resolve("planned-tasks.json"), JSON.writeValueAsString(Map.of("tasks", tasks)));
        final Path requests = workstation.cache().resolve("simulated-model/results/requests.jsonl");
        Files.writeString(requests, """
                {"conversation":"greeting","number":1,"answer":"push the greeting"}
                {"conversation":"farewell","number":1,"answer":"wait for nothing"}
                {"conversation":"deputy","number":1,"answer":"watch the plan"}
                """);
    }

    private void stop(String issue, String story, String role) {
        final Map<String, String> change = Map.of("issues", board.id(issue), "story", board.id(story), "measured", "2", "bound", "1", "offer",
                issue.equals(STALLED) ? "offer-1" : "offer-2");
        event("TASK_STOPPED", "STALLED", role, "offer", change);
        event("ATTENTION_RAISED", "STOPPED_ON_REPORT", role, board.id(issue), change);
    }

    private void event(String kind, String reason, String role, String subject, Map<String, String> change) {
        events.add(Map.of("kind", kind, "reason", Map.of("code", reason), "subject", subject, "change", change,
                "maker", role.equals("deputy") ? Map.of("kind", "TASK", "role", role)
                        : Map.of("kind", role.isEmpty() ? "PERSON" : role)));
    }

    /** The logs of a task, in which the deputy's calls to the planner look like requests to the provider. */
    private Object task(String name, String caller, boolean running) throws IOException {
        final String container = "porelo-deputy-journey_" + name;
        final Path logs = Files.createDirectories(workstation.taskState(container));
        final String upstream = faults.contains(Fault.REAL_PROVIDER) ? "https://api.anthropic.com"
                : Files.readString(workstation.cache().resolve("simulated-model/results/address")).strip();
        Files.writeString(logs.resolve("vault.log"), "upstream  " + upstream + "\n"
                + "request   POST /v1/messages -> 200 from the provider\n".repeat(name.equals("deputy") ? 3 : 1));
        Files.writeString(logs.resolve("resolver.log"), "2026-01-02T03:04:05Z A api.anthropic.com refused\n");
        return Map.of("name", container, "project", "deputy-journey", "repository", "deputy-journey-words", "running", running,
                "activity", "UNKNOWN", "callerKey", caller);
    }

    boolean isReleased() {
        return state.equals("RUNNING");
    }

    private void serve() {
        try {
            while (true) {
                try (SocketChannel channel = server.accept()) {
                    answer(channel);
                }
            }
        } catch (IOException ex) {
            // The test has closed it.
        }
    }

    private void answer(SocketChannel channel) throws IOException {
        final ByteArrayOutputStream question = new ByteArrayOutputStream();
        final ByteBuffer part = ByteBuffer.allocate(4096);
        String text = "";
        while (!isWhole(text) && channel.read(part) >= 0) {
            question.write(part.array(), 0, part.position());
            part.clear();
            text = question.toString(StandardCharsets.UTF_8);
        }
        final String[] words = text.split(" ", 3);
        final Object found = answer(words[0], words[1]);
        final byte[] body = found.equals("") ? new byte[0] : JSON.writeValueAsBytes(found);
        final String status = found.equals("") ? "404 Not Found" : "200 ";
        // The real one does so only with a long answer.
        channel.write(ByteBuffer.wrap(("HTTP/1.1 " + status + "\r\nTransfer-Encoding: chunked\r\n\r\n").getBytes(StandardCharsets.UTF_8)));
        for (int i = 0; i < body.length; i += PART) {
            final int length = Math.min(PART, body.length - i);
            channel.write(ByteBuffer.wrap((Integer.toHexString(length) + "\r\n").getBytes(StandardCharsets.UTF_8)));
            channel.write(ByteBuffer.wrap(body, i, length));
            channel.write(ByteBuffer.wrap("\r\n".getBytes(StandardCharsets.UTF_8)));
        }
        channel.write(ByteBuffer.wrap("0\r\n\r\n".getBytes(StandardCharsets.UTF_8)));
    }

    private static boolean isWhole(String text) {
        final int end = text.indexOf("\r\n\r\n");
        return end > 0 && text.contains("Content-Length: " + (text.length() - end - 4) + "\r\n");
    }

    private synchronized Object answer(String method, String path) throws IOException {
        final String project = "/projects/deputy-journey";
        if (path.equals("/plans")) {
            final List<Object> plans = new ArrayList<>(List.of(
                    Map.of("project", "deputy-journey", "id", "the plan of an earlier run", "state", "ENDED")));
            if (!state.isEmpty()) {
                plans.add(Map.of("project", "deputy-journey", "id", PLAN, "state", state));
            }
            return Map.of("plans", plans);
        }
        if (!Files.exists(workstation.projectFile("deputy-journey"))) {
            return "";
        }
        if (!method.equals("GET")) {
            orders.add(method + " " + path);
        }
        final List<String> issues = faults.contains(Fault.ONE_STORY) ? List.of(HEALTHY) : List.of(HEALTHY, STALLED);
        final String plan = project + "/plans/" + PLAN;
        if (path.equals(project + "/plan-candidates")) {
            // Until it is asked to read anew once it knows the project, it shows what an earlier run has left.
            final List<Object> reasons = orders.stream().filter(("POST " + project + "/refresh")::equals).count() < 2
                    ? List.of(Map.of("kind", "NOT_IN_BACKLOG")) : List.of();
            return Map.of("candidates", List.of(Map.of("issue", board.id(HEALTHY), "reasons", reasons),
                    Map.of("issue", board.id(STALLED), "reasons", List.of())));
        } else if (path.equals(plan + "/draft") && method.equals("GET")) {
            if (faults.remove(Fault.BROKEN_DRAFT)) {
                return "";
            }
            return Map.of("issues", issues.stream().map(issue -> Map.of("issue", board.id(issue))).toList(), "draftAnalysis", "analysis-1",
                    "checks", List.of(), "revision", 3);
        } else if (path.equals(plan + "/draft?seen=3")) {
            state = "";
        } else if (path.equals(plan + "/end")) {
            state = "ENDED";
        } else if (path.equals(plan)) {
            return Map.of("revision", 9, "deputy", Map.of("switches", deputy ? List.of(Map.of("on", true)) : List.of()));
        } else if (path.startsWith(plan + "/events?since=")) {
            // A page for each event.
            final int since = Integer.parseInt(path.substring(path.indexOf('=') + 1));
            if (faults.contains(Fault.SAME_PAGE)) {
                return Map.of("events", List.of(), "next", since);
            }
            final List<Object> page = events.subList(since - 1, Math.min(since, events.size()));
            return since < events.size() ? Map.of("events", page, "next", since + 1) : Map.of("events", page);
        } else if (path.equals(project + "/analyses/analysis-1")) {
            return Map.of("state", analysis, "standing", "READY", "points",
                    issues.stream().map(issue -> Map.of("issue", board.id(issue))).toList());
        } else if (!path.equals(project + "/refresh") && !path.endsWith("/work/stop")) {
            throw new IOException("unexpected: " + method + " " + path);
        }
        return Map.of();
    }

    @Override
    public void close() throws IOException {
        server.close();
    }
}
