package com.greenviya.restore;

import com.greenviya.restore.TreeLifecycleController.CheckSeen;
import com.greenviya.restore.TreeLifecycleController.Period;
import com.greenviya.restore.TreeLifecycleController.TreeSeen;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** Pure survival arithmetic. checks must be in date order. */
final class Survival {
    private Survival() {}

    static List<Period> report(List<TreeSeen> trees, List<CheckSeen> checks, LocalDate today) {
        Map<UUID, List<CheckSeen>> byTree = checks.stream().collect(Collectors.groupingBy(CheckSeen::treeId));
        List<Integer> marks = new ArrayList<>(List.of(30, 90, 180, 365));
        long oldest = trees.stream().mapToLong(t -> today.toEpochDay() - t.plantedOn().toEpochDay()).max().orElse(0);
        for (int days = 730; days <= oldest; days += 365) marks.add(days);
        List<Period> out = new ArrayList<>();
        for (int i = 0; i < marks.size(); i++) {
            int days = marks.get(i);
            int next = i + 1 < marks.size() ? marks.get(i + 1) : days + 365;
            int cohort = 0, alive = 0, lost = 0;
            for (TreeSeen tree : trees) {
                LocalDate from = tree.plantedOn().plusDays(days), until = tree.plantedOn().plusDays(next);
                if (from.isAfter(today)) continue;
                cohort++;
                Boolean state = null;
                for (CheckSeen c : byTree.getOrDefault(tree.id(), List.of())) {
                    // A tree found dead stays dead; replacements are separate trees.
                    if (!c.alive() && c.checkedOn().isBefore(until)) { state = false; break; }
                    if (c.alive() && !c.checkedOn().isBefore(from) && c.checkedOn().isBefore(until)) state = true;
                }
                if (Boolean.TRUE.equals(state)) alive++;
                else if (Boolean.FALSE.equals(state)) lost++;
            }
            int known = alive + lost;
            out.add(new Period(days, cohort, alive, lost, cohort - known, known == 0 ? null : Math.round(100f * alive / known)));
        }
        return out;
    }
}
