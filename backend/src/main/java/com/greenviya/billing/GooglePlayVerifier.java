package com.greenviya.billing;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

/** Google Play subscriptions, checked through the Android Publisher API with a service account. */
@Component
public class GooglePlayVerifier implements StoreVerifier {
    private final String packageName;
    private final String email;
    private final String key;
    private final String api;
    private final String tokenUrl;

    public GooglePlayVerifier(@Value("${GOOGLE_PLAY_PACKAGE:}") String packageName,
            @Value("${GOOGLE_PLAY_SERVICE_EMAIL:}") String email, @Value("${GOOGLE_PLAY_PRIVATE_KEY:}") String key,
            @Value("${GOOGLE_PLAY_API:https://androidpublisher.googleapis.com}") String api,
            @Value("${GOOGLE_PLAY_TOKEN_URL:https://oauth2.googleapis.com/token}") String tokenUrl) {
        this.packageName = packageName;
        this.email = email;
        this.key = key;
        this.api = api;
        this.tokenUrl = tokenUrl;
    }

    @Override public String store() { return "GOOGLE"; }
    @Override public boolean configured() { return !packageName.isBlank() && !email.isBlank() && !key.isBlank(); }

    @Override
    public Purchase verify(String token) {
        JsonNode res = RestClient.create().get()
                .uri(api + "/androidpublisher/v3/applications/{p}/purchases/subscriptionsv2/tokens/{t}", packageName, token)
                .header("Authorization", "Bearer " + accessToken()).retrieve().body(JsonNode.class);
        String state = res == null ? "" : res.path("subscriptionState").asString("");
        if (!state.equals("SUBSCRIPTION_STATE_ACTIVE") && !state.equals("SUBSCRIPTION_STATE_IN_GRACE_PERIOD")
                && !state.equals("SUBSCRIPTION_STATE_CANCELED")) {
            throw new IllegalStateException("Not an active subscription");
        }
        JsonNode item = res.path("lineItems").path(0);
        return new Purchase(res.path("latestOrderId").asString(token), item.path("productId").asString(""),
                Instant.parse(item.path("expiryTime").asString("")));
    }

    private String accessToken() {
        try {
            String pem = key.replace("\\n", "").replaceAll("-----[A-Z ]+-----|\\s", "");
            var rsa = (RSAPrivateKey) KeyFactory.getInstance("RSA")
                    .generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(pem)));
            var now = Instant.now();
            var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), new JWTClaimsSet.Builder().issuer(email)
                    .claim("scope", "https://www.googleapis.com/auth/androidpublisher").audience(tokenUrl)
                    .issueTime(Date.from(now)).expirationTime(Date.from(now.plusSeconds(600))).build());
            jwt.sign(new RSASSASigner(rsa));
            var form = new LinkedMultiValueMap<String, String>();
            form.add("grant_type", "urn:ietf:params:oauth:grant-type:jwt-bearer");
            form.add("assertion", jwt.serialize());
            JsonNode res = RestClient.create().post().uri(tokenUrl).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form).retrieve().body(JsonNode.class);
            return res.path("access_token").asString("");
        } catch (Exception e) {
            throw new IllegalStateException("Could not sign in to Google Play", e);
        }
    }
}
