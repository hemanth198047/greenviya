package com.greenviya.health;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.junit.jupiter.api.Test;

class TriageTest {
    @Test
    void wetSoilPointsToOverwateringNotThirst() {
        var causes = Triage.assess(Set.of("YELLOW_LEAVES", "WILTING"), "WET");
        assertEquals("Overwatering or poor drainage", causes.getFirst().name());
        assertTrue(causes.stream().noneMatch(c -> c.name().equals("Underwatering")));
    }

    @Test
    void confidenceIsNeverOverstated() {
        Triage.assess(Triage.SYMPTOMS, null)
                .forEach(c -> assertTrue(Set.of("LOW", "MODERATE").contains(c.confidence())));
    }
}
