package org.fuin.porelo.journeys;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class FaultTest {

    @Test
    void findsBothMistakesInThePullRequest() {
        assertThat(Fault.in(Fault.CODE)).as("before a repair").containsExactly(Fault.DISCOUNT, Fault.AVERAGE);
    }

    @Test
    void newSpacesAndParenthesesRepairNothing() {
        final String code = Fault.CODE.replace("price + price * percent / 100", "price + (price*percent / 100)")
                .replace("i <= prices.length", "i<=prices.length");

        assertThat(Fault.in(code)).as("it still calculates the same").containsExactly(Fault.DISCOUNT, Fault.AVERAGE);
    }

    @Test
    void acceptsEveryUsualRepair() {
        final String code = Fault.CODE.replace("price + price", "price - price");

        assertThat(Fault.in(code.replace("i <= prices", "i < prices"))).as("one step less").isEmpty();
        assertThat(Fault.in(code.replace("prices.length; i++", "prices.length - 1; i++"))).as("the last index").isEmpty();
    }
}
