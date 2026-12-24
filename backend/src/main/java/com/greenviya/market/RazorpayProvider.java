package com.greenviya.market;

import com.greenviya.common.ApiException;
import com.greenviya.common.AppProperties;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Razorpay Payment Links. Written from the public documentation and never run against the live service. */
@Component
public class RazorpayProvider implements PaymentProvider {
    private final AppProperties.Payments config;
    private final RestClient http;
    private final ObjectMapper json;

    public RazorpayProvider(AppProperties props, ObjectMapper json) {
        this.json = json;
        this.config = props.payments();
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.http = RestClient.builder().requestFactory(factory).baseUrl(config.baseUrl()).build();
    }

    @Override
    public boolean configured() {
        return "razorpay".equalsIgnoreCase(config.provider()) && !config.keyId().isBlank()
                && !config.keySecret().isBlank() && !config.webhookSecret().isBlank();
    }

    @Override
    public String name() { return "razorpay"; }

    @Override
    public Link createLink(long amountMinor, String reference, String description) {
        try {
            JsonNode res = http.post().uri("/v1/payment_links")
                    .headers(h -> h.setBasicAuth(config.keyId(), config.keySecret()))
                    .contentType(MediaType.APPLICATION_JSON)
                    // Sent as bytes so the request has a Content-Length.
                    .body(json.writeValueAsBytes(Map.of("amount", amountMinor, "currency", "INR",
                            "accept_partial", false, "reference_id", reference, "description", description)))
                    .retrieve().body(JsonNode.class);
            if (res == null || res.path("id").asString("").isEmpty() || !res.path("short_url").asString("").startsWith("https://")) {
                throw failed();
            }
            return new Link(res.path("id").asString(), res.path("short_url").asString());
        } catch (RestClientException e) {
            throw failed();
        }
    }

    private static ApiException failed() {
        return new ApiException(HttpStatus.BAD_GATEWAY, "The payment provider did not respond. Try again later.");
    }

    @Override
    public boolean authentic(byte[] body, String signature) {
        if (!configured() || signature == null) return false;
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(config.webhookSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] expected = HexFormat.of().formatHex(mac.doFinal(body)).getBytes(StandardCharsets.US_ASCII);
            return MessageDigest.isEqual(expected, signature.getBytes(StandardCharsets.US_ASCII));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
