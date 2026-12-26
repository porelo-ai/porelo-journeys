package org.fuin.porelo.journeys;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import org.junit.jupiter.api.Test;

/** A wrong choice would run the journeys with another model, or send the key of one provider to another. */
class AgentModelTest {

    @Test
    void usesTheAgentsOwnProviderIfNothingIsSet() {
        assertThat(AgentModel.of(Map.of("PORELO_JOURNEYS_MODEL", "")).options()).as("options")
                .containsExactly("--model", "claude-haiku-5-5");
    }

    @Test
    void usesTheProviderAndTheModelOfTheEnvironment() {
        assertThat(AgentModel.of(Map.of("PORELO_JOURNEYS_PROVIDER", "openrouter", "PORELO_JOURNEYS_MODEL", "some/model"))
                .options()).as("options").containsExactly("--provider", "openrouter", "--model", "some/model");
    }

    @Test
    void namesAModelForTheWindowOnlyIfTheEnvironmentDoes() {
        assertThat(AgentModel.named(Map.of("PORELO_JOURNEYS_MODEL", "some/model"))).as("the model to type")
                .contains("some/model");
        assertThat(AgentModel.named(Map.of())).as("the window's own choice stays").isEmpty();
    }

    @Test
    void refusesAProviderWithoutAModel() {
        assertThatThrownBy(() -> AgentModel.of(Map.of("PORELO_JOURNEYS_PROVIDER", "openrouter"))).as("a missing model")
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("PORELO_JOURNEYS_MODEL");
    }
}
