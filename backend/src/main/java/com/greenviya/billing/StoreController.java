package com.greenviya.billing;

import com.greenviya.common.AdultOnly;
import com.greenviya.common.ApiException;
import com.greenviya.common.Audit;
import com.greenviya.common.Current;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/** Applies a subscription bought inside the iOS or Android app, after the store confirms it. */
@RestController
@RequestMapping("/api/v1/me/billing/store")
public class StoreController {
    record Claim(@NotNull @Pattern(regexp = "APPLE|GOOGLE") String store, @NotBlank @Size(max = 2000) String token) {}

    private static final List<String> PLANS = List.of("PLUS", "FAMILY", "PROFESSIONAL", "COMMUNITY", "ENTERPRISE");

    private final List<StoreVerifier> verifiers;
    private final JdbcClient db;
    private final Audit audit;
    private final Environment env;

    public StoreController(List<StoreVerifier> verifiers, JdbcClient db, Audit audit, Environment env) {
        this.verifiers = verifiers;
        this.db = db;
        this.audit = audit;
        this.env = env;
    }

    @AdultOnly
    @PostMapping
    @Transactional
    Map<String, String> apply(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Claim in) {
        StoreVerifier verifier = verifiers.stream().filter(v -> v.store().equals(in.store()) && v.configured()).findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Store purchases are not set up on this server"));
        StoreVerifier.Purchase purchase;
        try {
            purchase = verifier.verify(in.token());
        } catch (RuntimeException e) {
            throw ApiException.bad("The store could not confirm this purchase");
        }
        // STORE_PRODUCT_<PLAN> names the product id sold in the stores for that plan.
        String plan = PLANS.stream().filter(p -> !purchase.productId().isBlank()
                && purchase.productId().equals(env.getProperty("STORE_PRODUCT_" + p))).findFirst()
                .orElseThrow(() -> ApiException.bad("That product is not one of Greenviya's plans"));
        if (!purchase.expiresAt().isAfter(Instant.now())) throw ApiException.bad("That purchase has ended");
        UUID me = Current.id(jwt);
        var expires = purchase.expiresAt().atOffset(ZoneOffset.UTC);
        db.sql("insert into store_purchases(store, purchase_id, user_id, plan, expires_at) values (?,?,?,?,?) "
                + "on conflict do nothing").params(verifier.store(), purchase.id(), me, plan, expires).update();
        UUID owner = db.sql("select user_id from store_purchases where store = ? and purchase_id = ?")
                .params(verifier.store(), purchase.id()).query(UUID.class).single();
        if (!owner.equals(me)) throw ApiException.bad("That purchase belongs to another account");
        db.sql("update users set plan = ?, plan_expires_at = ? where id = ? "
                + "and (plan = 'FREE' or plan_expires_at is not null and (plan = ? or plan_expires_at < ?))")
                .params(plan, expires, me, plan, expires).update();
        audit.log(me, "STORE_PURCHASE", plan);
        return Map.of("plan", plan);
    }
}
