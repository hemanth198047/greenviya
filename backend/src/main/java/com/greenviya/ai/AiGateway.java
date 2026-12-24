package com.greenviya.ai;

import com.greenviya.common.ApiException;
import com.greenviya.common.AppProperties;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.springframework.beans.factory.annotation.Value;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Every model call goes through here for consent, quota, usage records and error handling. */
@Service
public class AiGateway {
    private static final Logger log = LoggerFactory.getLogger(AiGateway.class);

    private final JdbcClient db;
    private final AppProperties.Ai config;
    private final List<AiProvider> providers;
    private final JsonMapper json;

    private final AppProperties.Ai fallback;
    private final org.springframework.core.env.Environment env;
    private static final java.util.Set<String> CACHED = java.util.Set.of("JOURNAL_SUMMARY", "AGENT_PLAN", "LAYOUT");

    public AiGateway(JdbcClient db, AppProperties props, List<AiProvider> providers, JsonMapper json,
            @Value("${AI_FALLBACK_PROVIDER:none}") String provider, @Value("${AI_FALLBACK_BASE_URL:}") String baseUrl,
            @Value("${AI_FALLBACK_API_KEY:}") String apiKey, @Value("${AI_FALLBACK_MODEL:}") String model,
            org.springframework.core.env.Environment env) {
        this.env = env;
        this.fallback = new AppProperties.Ai(provider, baseUrl, apiKey, model, 0);
        this.db = db;
        this.config = props.ai();
        this.providers = providers;
        this.json = json;
    }

    public AiProvider.Reply complete(UUID userId, String feature, AiProvider.Request request) {
        AiProvider provider = providers.stream().filter(p -> p.id().equalsIgnoreCase(config.provider())).findFirst()
                .filter(p -> !config.model().isBlank())
                .orElseThrow(() -> new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                        "AI features are not configured on this server"));
        // AI_MODEL_<TASK> picks another model of the same service for that task, e.g. a cheaper one for summaries.
        String chosen = env.getProperty("AI_MODEL_" + feature, "").trim();
        var use = chosen.isEmpty() ? config
                : new AppProperties.Ai(config.provider(), config.baseUrl(), config.apiKey(), chosen, config.dailyLimit());
        boolean consent = db.sql("select ai_consent from profiles where user_id = ?").param(userId)
                .query(Boolean.class).single();
        if (!consent) throw new ApiException(HttpStatus.FORBIDDEN, "Turn on AI features in Settings first");
        // An identical repeat of a summary or plan within a day costs nothing and uses no quota.
        String cacheKey = CACHED.contains(feature) && request.jpeg() == null ? hash(userId + "|" + feature + "|" + use.model()
                + "|" + request.system() + "|" + request.turns()) : null;
        if (cacheKey != null) {
            var hit = db.sql("select reply from ai_cache where key = ? and created_at > now() - interval '1 day'")
                    .param(cacheKey).query(String.class).optional();
            if (hit.isPresent()) return new AiProvider.Reply(hit.get(), 0, 0);
        }
        // Reserve before calling so concurrent requests cannot exceed the daily limit by much.
        long usageId = db.sql("insert into ai_usage(user_id, feature, provider, model) values (?,?,?,?) returning id")
                .params(userId, feature, provider.id(), use.model()).query(Long.class).single();
        long used = db.sql("select count(*) from ai_usage where user_id = ? and created_at > now() - interval '1 day'")
                .param(userId).query(Long.class).single();
        if (used > dailyLimit(userId)) {
            db.sql("delete from ai_usage where id = ?").param(usageId).update();
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "You have reached today's AI limit");
        }
        AiProvider.Reply reply;
        try {
            reply = provider.complete(request, use);
        } catch (RuntimeException e) {
            log.warn("AI call failed: {}", e.getClass().getSimpleName());
            reply = tryFallback(request, usageId);
        }
        db.sql("update ai_usage set input_tokens = ?, output_tokens = ?, succeeded = true where id = ?")
                .params(reply.inputTokens(), reply.outputTokens(), usageId).update();
        if (cacheKey != null) {
            db.sql("insert into ai_cache(key, user_id, reply) values (?,?,?) on conflict (key) do update "
                    + "set reply = excluded.reply, created_at = now()").params(cacheKey, userId, reply.text()).update();
        }
        return reply;
    }

    private AiProvider.Reply tryFallback(AiProvider.Request request, long usageId) {
        var second = providers.stream().filter(p -> p.id().equalsIgnoreCase(fallback.provider()))
                .findFirst().filter(p -> !fallback.model().isBlank());
        if (second.isPresent()) {
            try {
                var reply = second.get().complete(request, fallback);
                db.sql("update ai_usage set provider = ?, model = ? where id = ?")
                        .params(second.get().id(), fallback.model(), usageId).update();
                return reply;
            } catch (RuntimeException e) {
                log.warn("AI fallback failed: {}", e.getClass().getSimpleName());
            }
        }
        throw new ApiException(HttpStatus.BAD_GATEWAY, "The AI service did not respond. Try again later.");
    }

    private static String hash(String s) { return com.greenviya.auth.Tokens.sha256(s); }

    /** The limit that applies to this account today. */
    public int dailyLimit(UUID userId) {
        boolean paid = db.sql("select plan <> 'FREE' and (plan_expires_at is null or plan_expires_at > now()) from users where id = ?")
                .param(userId).query(Boolean.class).single();
        return config.dailyLimit() * (paid ? com.greenviya.plan.PlanController.PLUS_AI_MULTIPLIER : 1);
    }

    public boolean configured() {
        return !config.model().isBlank() && providers.stream().anyMatch(p -> p.id().equalsIgnoreCase(config.provider()));
    }

    /** Parses the first JSON object in a reply; models sometimes wrap it in prose or code fences. */
    public JsonNode parseObject(String text) {
        int from = text.indexOf('{');
        int to = text.lastIndexOf('}');
        if (from >= 0 && to > from) {
            try {
                return json.readTree(text.substring(from, to + 1));
            } catch (RuntimeException ignored) {
                // fall through
            }
        }
        throw new ApiException(HttpStatus.BAD_GATEWAY, "The AI reply was not usable. Try again.");
    }
}
