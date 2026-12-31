package com.carepulse.journey;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/** State pattern: the only place that knows which journey transitions are legal. */
@Component
public class JourneyStateMachine {

    private static final Map<JourneyState, Set<JourneyState>> ALLOWED = Map.of(
            JourneyState.ACTIVE, EnumSet.of(JourneyState.WAITING, JourneyState.COMPLETED, JourneyState.SUPPRESSED),
            JourneyState.WAITING, EnumSet.of(JourneyState.ACTIVE, JourneyState.COMPLETED, JourneyState.SUPPRESSED),
            JourneyState.COMPLETED, EnumSet.noneOf(JourneyState.class),
            JourneyState.SUPPRESSED, EnumSet.noneOf(JourneyState.class));

    public boolean canTransition(JourneyState from, JourneyState to) {
        return ALLOWED.get(from).contains(to);
    }

    public JourneyState transition(JourneyState from, JourneyState to) {
        if (!canTransition(from, to)) {
            throw new IllegalStateException("Illegal journey transition " + from + " -> " + to);
        }
        return to;
    }

    public void apply(JourneyInstance journey, JourneyState to) {
        journey.setState(transition(journey.getState(), to));
    }
}
