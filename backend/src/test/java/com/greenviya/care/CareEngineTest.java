package com.greenviya.care;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class CareEngineTest {
    private static CareEngine.Conditions conditions(Double litres, String sun) {
        return new CareEngine.Conditions(litres, sun, false, null);
    }

    @Test
    void smallPotInFullSunIsWateredSoonerAndSaysWhy() {
        var result = CareEngine.interval("WATER", 8, 1.0, conditions(2.0, "FULL"));
        assertEquals(5, result.days());
        assertTrue(result.reason().contains("full sun"));
    }

    @Test
    void intervalNeverDropsBelowOneDay() {
        assertEquals(1, CareEngine.interval("WATER", 1, 0.3, conditions(1.0, "FULL")).days());
    }

    @Test
    void conditionsOnlyChangeWatering() {
        assertEquals(30, CareEngine.interval("FERTILIZE", 30, 1.0, conditions(1.0, "FULL")).days());
    }

    @Test
    void noRainAdviceWithoutAForecast() {
        assertNull(CareEngine.rainAdvice(true, null, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 1)));
    }
}
