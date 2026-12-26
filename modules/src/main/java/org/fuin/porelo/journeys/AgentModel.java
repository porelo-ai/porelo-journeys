package org.fuin.porelo.journeys;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The model that the agent uses.
 *
 * @param name Its name at the provider.
 * @param provider Who serves it, as Porelo names them, or empty for the agent's own provider.
 */
record AgentModel(String name, Optional<String> provider) {

    /** Enough for the requests of the journeys, and inexpensive. */
    static final AgentModel DEFAULT = new AgentModel("claude-haiku-5-5", Optional.empty());

    static final String MODEL_VARIABLE = "PORELO_JOURNEYS_MODEL";

    static final String PROVIDER_VARIABLE = "PORELO_JOURNEYS_PROVIDER";

    /** The name of the model if the environment names one. Otherwise, the window's own choice stays. */
    static Optional<String> named(Map<String, String> environment) {
        return value(environment, MODEL_VARIABLE);
    }

    /** Reads another choice from the environment, such as that of the run every night. */
    static AgentModel of(Map<String, String> environment) {
        final Optional<String> model = value(environment, MODEL_VARIABLE);
        final Optional<String> provider = value(environment, PROVIDER_VARIABLE);
        if (model.isEmpty() && provider.isPresent()) {
            throw new IllegalArgumentException(PROVIDER_VARIABLE + " is set without " + MODEL_VARIABLE
                    + ", but every provider has its own names for models");
        }
        return model.map(name -> new AgentModel(name, provider)).orElse(DEFAULT);
    }

    private static Optional<String> value(Map<String, String> environment, String variable) {
        return Optional.ofNullable(environment.get(variable)).filter(value -> !value.isBlank());
    }

    /** The options with which Porelo starts a task. */
    List<String> options() {
        final List<String> options = new ArrayList<>();
        provider.ifPresent(value -> options.addAll(List.of("--provider", value)));
        options.addAll(List.of("--model", name));
        return options;
    }
}
