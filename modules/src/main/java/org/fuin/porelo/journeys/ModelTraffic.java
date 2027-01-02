package org.fuin.porelo.journeys;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Outcome;

/**
 * Shows from Porelo's own logs of the tasks that no request reached a real provider or the agent's maker. Neither the agent
 * nor the simulated model writes them.
 */
final class ModelTraffic {

    /** Hosts of the maker of Claude Code. Porelo allows some of them, besides the one of the provider. */
    private static final List<String> MAKER = List.of("anthropic.com", "claude.ai", "claude.com");

    private static final Pattern UPSTREAM = Pattern.compile("upstream\\s+(\\S+)");

    /** A request that Porelo has passed on, with the provider's answer. */
    private static final Pattern PASSED_ON = Pattern.compile("request\\s+.* -> [0-9]{3} from the provider");

    /** Time, type and name of a question, and what became of it. */
    private static final Pattern ALLOWED = Pattern.compile("\\S+ \\S+ (\\S+) allowed");

    /** Porelo writes a request into its log after the answer has passed. */
    private static final Duration LOG_LIMIT = Duration.ofSeconds(10);

    private final Workstation workstation;

    private final Porelo porelo;

    private final SimulatedModel model;

    ModelTraffic(Workstation workstation, SimulatedModel model) {
        this.workstation = workstation;
        this.porelo = new Porelo(workstation);
        this.model = model;
    }

    /** Adds to an outcome that only the simulated model was asked until now, if the run uses it. */
    Outcome with(Outcome outcome) {
        return !model.isChosen() ? outcome
                : outcome.and(Outcome.temporary("the simulated model received exactly the requests that Porelo passed on",
                                () -> passedOn(containers()) == model.requests().size()).within(LOG_LIMIT))
                        // The last ones, since nothing is looked at again that has held once.
                        .and(Outcome.temporary(Condition.equal("what the tasks asked elsewhere than the simulated model", List.of(),
                                this::elsewhere)))
                        .and(Outcome.temporary("every request of an agent had an answer", () -> model.missing().isEmpty()));
    }

    private List<String> containers() throws Exception {
        return porelo.tasks().stream().map(Porelo.Task::container).toList();
    }

    private List<String> elsewhere() throws Exception {
        final List<String> elsewhere = new ArrayList<>();
        for (final String container : containers()) {
            elsewhere.addAll(elsewhere(container));
        }
        return elsewhere;
    }

    /** What went elsewhere from a running task, or could have. */
    List<String> elsewhere(String container) throws IOException {
        final List<String> elsewhere = new ArrayList<>();
        final List<String> upstreams = new ArrayList<>();
        for (final String line : log(container, "vault.log")) {
            final Matcher upstream = UPSTREAM.matcher(line);
            if (upstream.matches()) {
                upstreams.add(upstream.group(1));
            }
        }
        if (upstreams.isEmpty()) {
            elsewhere.add("Porelo does not say where the model requests of " + container + " go");
        }
        for (final String upstream : upstreams) {
            if (!withoutSlash(upstream).equals(withoutSlash(model.address()))) {
                elsewhere.add("model requests go to " + upstream);
            }
        }
        final List<String> hosts = forbidden();
        for (final String line : new TreeSet<>(log(container, "resolver.log"))) {
            final Matcher allowed = ALLOWED.matcher(line);
            if (allowed.matches() && hosts.stream().anyMatch(host -> isOf(allowed.group(1), host))) {
                elsewhere.add(line);
            }
        }
        return elsewhere;
    }

    /** How many requests Porelo has passed on for these tasks. The model must have received as many. */
    int passedOn(List<String> containers) throws IOException {
        int count = 0;
        for (final String container : containers) {
            count += (int) log(container, "vault.log").stream().filter(line -> PASSED_ON.matcher(line).matches()).count();
        }
        return count;
    }

    private static boolean isOf(String name, String host) {
        final String plain = name.toLowerCase(Locale.ROOT).replaceFirst("\\.$", "");
        return plain.equals(host) || plain.endsWith("." + host);
    }

    private static String withoutSlash(String address) {
        return address.replaceFirst("/$", "");
    }

    /** The maker's hosts and those of every provider that Porelo knows. */
    private List<String> forbidden() throws IOException {
        final List<String> hosts = new ArrayList<>(MAKER);
        for (final Path directory : List.of(workstation.packaged().resolve("providers"), workstation.poreloData().resolve("providers"))) {
            if (!Files.isDirectory(directory)) {
                continue;
            }
            try (Stream<Path> files = Files.list(directory)) {
                for (final Path file : files.filter(each -> each.toString().endsWith(".yaml")).toList()) {
                    for (final String line : Files.readAllLines(file)) {
                        if (line.startsWith("upstream:")) {
                            final String host = URI.create(line.substring("upstream:".length()).strip()).getHost();
                            if (host != null) {
                                hosts.add(host.toLowerCase(Locale.ROOT));
                            }
                        }
                    }
                }
            }
        }
        return hosts;
    }

    /** A missing log is an error: nobody could tell then. */
    private List<String> log(String container, String name) throws IOException {
        return Files.readAllLines(workstation.taskState(container).resolve(name));
    }
}
