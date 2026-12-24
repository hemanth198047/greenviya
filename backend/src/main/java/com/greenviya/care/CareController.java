package com.greenviya.care;

import com.greenviya.common.Current;
import com.greenviya.garden.GardenAccess;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class CareController {
    record Complete(@Pattern(regexp = "DRY|OK|WET") String soil, @Size(max = 500) String note,
                    @Size(max = 64) String clientRef) {}
    record Snooze(@Min(1) @Max(30) int days) {}
    record NewSchedule(@NotNull @Pattern(regexp = "WATER|FERTILIZE|PRUNE|REPOT|INSPECT|HARVEST|MULCH|COMPOST|PROPAGATE|SEED_COLLECTION") String careType,
                       @Min(1) @Max(1095) int intervalDays, @NotNull LocalDate firstDue) {}

    private final CareService care;
    private final GardenAccess access;

    public CareController(CareService care, GardenAccess access) {
        this.care = care;
        this.access = access;
    }

    @GetMapping("/care/due")
    List<CareService.Due> due(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "0") int days) {
        return care.due(Current.id(jwt), Math.max(0, Math.min(days, 90)));
    }

    @GetMapping("/care/calendar")
    List<CareService.Due> calendar(@AuthenticationPrincipal Jwt jwt,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return care.calendar(Current.id(jwt), from, to);
    }

    @PostMapping("/care/schedules/{id}/complete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void complete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Complete c) {
        care.complete(Current.id(jwt), id, c.soil(), c.note(), c.clientRef());
    }

    @PostMapping("/care/schedules/{id}/snooze")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void snooze(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Snooze s) {
        care.snooze(Current.id(jwt), id, s.days());
    }

    @GetMapping("/plants/{plantId}/schedules")
    List<CareService.Schedule> schedules(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID plantId) {
        access.requirePlant(Current.id(jwt), plantId, GardenAccess.Role.VIEWER);
        return care.forPlant(plantId);
    }

    @PostMapping("/plants/{plantId}/schedules")
    @ResponseStatus(HttpStatus.CREATED)
    void addSchedule(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID plantId,
            @Valid @RequestBody NewSchedule s) {
        access.requirePlant(Current.id(jwt), plantId, GardenAccess.Role.EDITOR);
        care.add(plantId, s.careType(), s.intervalDays(), s.firstDue());
    }
}
