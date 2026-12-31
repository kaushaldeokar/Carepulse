package com.carepulse.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.carepulse.journey.JourneyState;
import com.carepulse.journey.JourneyStateMachine;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class JourneyStateMachineTest {

    private final JourneyStateMachine machine = new JourneyStateMachine();

    @ParameterizedTest
    @CsvSource({
            "ACTIVE,WAITING", "ACTIVE,COMPLETED", "ACTIVE,SUPPRESSED",
            "WAITING,ACTIVE", "WAITING,COMPLETED", "WAITING,SUPPRESSED"})
    void allowsValidTransitions(JourneyState from, JourneyState to) {
        assertThat(machine.transition(from, to)).isEqualTo(to);
    }

    @ParameterizedTest
    @CsvSource({
            "COMPLETED,ACTIVE", "COMPLETED,WAITING", "COMPLETED,SUPPRESSED",
            "SUPPRESSED,ACTIVE", "SUPPRESSED,WAITING", "SUPPRESSED,COMPLETED",
            "ACTIVE,ACTIVE", "WAITING,WAITING"})
    void rejectsInvalidTransitions(JourneyState from, JourneyState to) {
        assertThatThrownBy(() -> machine.transition(from, to))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(from + " -> " + to);
    }

    @Test
    void terminalStatesHaveNoExit() {
        for (JourneyState to : JourneyState.values()) {
            assertThat(machine.canTransition(JourneyState.COMPLETED, to)).isFalse();
            assertThat(machine.canTransition(JourneyState.SUPPRESSED, to)).isFalse();
        }
    }
}
