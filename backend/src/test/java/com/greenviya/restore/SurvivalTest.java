package com.greenviya.restore;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SurvivalTest {
    @Test
    void uncheckedTreesAreUnknownAndDeadTreesStayDead() {
        LocalDate today = LocalDate.of(2026, 12, 1), planted = today.minusDays(120);
        UUID alive = UUID.randomUUID(), dead = UUID.randomUUID(), unseen = UUID.randomUUID();
        var report = Survival.report(
                List.of(new TreeLifecycleController.TreeSeen(alive, planted), new TreeLifecycleController.TreeSeen(dead, planted),
                        new TreeLifecycleController.TreeSeen(unseen, planted)),
                List.of(new TreeLifecycleController.CheckSeen(dead, planted.plusDays(10), false),
                        new TreeLifecycleController.CheckSeen(alive, planted.plusDays(95), true)),
                today);
        var ninety = report.get(1);
        assertEquals(3, ninety.cohort());
        assertEquals(1, ninety.alive());
        assertEquals(1, ninety.lost());
        assertEquals(1, ninety.notChecked());
        assertEquals(50, ninety.survivalPercent());
        assertEquals(0, report.get(2).cohort());
    }
}
