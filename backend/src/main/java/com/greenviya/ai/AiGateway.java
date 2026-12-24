package com.greenviya.ai;

import com.greenviya.common.ApiException;
import com.greenviya.common.AppProperties;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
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

    public AiGateway(JdbcClient db, AppProperties props, List<AiProvider> providers, JsonMapper json) {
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
        boolean consent = db.sql("select ai_consent from profiles where user_id = ?").param(userId)
                .query(Boolean.class).single();
        if (!consent) throw new ApiException(HttpStatus.FORBIDDEN, "Turn on AI features in Settings first");
        // Reserve before calling so concurrent requests cannot exceed the daily limit by much.
        long usageId = db.sql("insert into ai_usage(user_id, feature, provider, model) values (?,?,?,?) returning id")
                .params(userId, feature, provider.id(), config.model()).query(Long.class).single();
        long used = db.sql("select count(*) from ai_usage where user_id = ? and created_at > now() - interval '1 day'")
                .param(userId).query(Long.class).single();
        boolean plus = db.sql("select plan <> 'FREE' and (plan_expires_at is null or plan_expires_at > now()) from users where id = ?").param(userId).query(Boolean.class).single();
        if (used > (long) config.dailyLimit() * (plus ? com.greenviya.plan.PlanController.PLUS_AI_MULTIPLIER : 1)) {
            db.sql("delete from ai_usage where id = ?").param(usageId).update();
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "You have reached today's AI limit");
        }
        try {
            AiProvider.Reply reply = provider.complete(request);
            db.sql("update ai_usage set input_tokens = ?, output_tokens = ?, succeeded = true where id = ?")
                    .params(reply.inputTokens(), reply.outputTokens(), usageId).update();
            return reply;
        } catch (RuntimeException e) {
            log.warn("AI call failed: {}", e.getClass().getSimpleName());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "The AI service did not respond. Try again later.");
        }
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
