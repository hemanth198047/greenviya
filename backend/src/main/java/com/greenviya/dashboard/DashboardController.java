package com.greenviya.dashboard;

import com.greenviya.care.CareService;
import com.greenviya.common.Current;
import com.greenviya.weather.WeatherService;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class DashboardController {
    public record Stats(int gardens, int plants, int careLast30Days, int unreadNotifications) {}
    public record Dashboard(String displayName, boolean onboarded, Stats stats, List<CareService.Due> due,
            WeatherService.Report weather) {}
    private record Me(String displayName, boolean onboarded, Double latitude, Double longitude) {}

    private final JdbcClient db;
    private final CareService care;
    private final WeatherService weather;

    public DashboardController(JdbcClient db, CareService care, WeatherService weather) {
        this.db = db;
        this.care = care;
        this.weather = weather;
    }

    @GetMapping("/api/v1/dashboard")
    Dashboard dashboard(@AuthenticationPrincipal Jwt jwt) {
        UUID id = Current.id(jwt);
        Me me = db.sql("select u.display_name, p.onboarded, p.latitude, p.longitude from users u "
                + "join profiles p on p.user_id = u.id where u.id = ?").param(id).query(Me.class).single();
        Stats stats = db.sql("""
                select
                  (select count(*) from garden_members where user_id = :u) as gardens,
                  (select count(*) from plants p join garden_members m on m.garden_id = p.garden_id
                     where m.user_id = :u and p.status = 'ACTIVE') as plants,
                  (select count(*) from care_events where user_id = :u
                     and occurred_at > now() - interval '30 days') as care_last30_days,
                  (select count(*) from notifications where user_id = :u and read_at is null) as unread_notifications
                """).param("u", id).query((rs, n) -> new Stats(rs.getInt(1), rs.getInt(2), rs.getInt(3), rs.getInt(4)))
                .single();
        return new Dashboard(me.displayName(), me.onboarded(), stats, care.due(id, 0),
                weather.report(me.latitude(), me.longitude()));
    }
}
