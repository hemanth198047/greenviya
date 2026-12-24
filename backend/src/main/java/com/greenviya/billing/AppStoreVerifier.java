package com.greenviya.billing;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.security.KeyFactory;
import java.security.interfaces.ECPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Apple subscriptions. The transaction is fetched from the App Store Server API over TLS using the transaction id
 * the app sends, so what the app claims is never trusted.
 */
@Component
public class AppStoreVerifier implements StoreVerifier {
    private final String bundleId;
    private final String issuer;
    private final String keyId;
    private final String key;
    private final String api;
    private final ObjectMapper json;

    public AppStoreVerifier(@Value("${APPLE_BUNDLE_ID:}") String bundleId, @Value("${APPLE_ISSUER_ID:}") String issuer,
            @Value("${APPLE_KEY_ID:}") String keyId, @Value("${APPLE_PRIVATE_KEY:}") String key,
            @Value("${APPLE_API:https://api.storekit.itunes.apple.com}") String api, ObjectMapper json) {
        this.bundleId = bundleId;
        this.issuer = issuer;
        this.keyId = keyId;
        this.key = key;
        this.api = api;
        this.json = json;
    }

    @Override public String store() { return "APPLE"; }
    @Override public boolean configured() { return !bundleId.isBlank() && !issuer.isBlank() && !keyId.isBlank() && !key.isBlank(); }

    @Override
    public Purchase verify(String transactionId) {
        if (!transactionId.matches("[0-9]{1,40}")) throw new IllegalStateException("Not a transaction id");
        JsonNode res = RestClient.create().get().uri(api + "/inApps/v1/transactions/{id}", transactionId)
                .header("Authorization", "Bearer " + token()).retrieve().body(JsonNode.class);
        String[] parts = res.path("signedTransactionInfo").asString("").split("\\.");
        if (parts.length != 3) throw new IllegalStateException("No transaction returned");
        JsonNode t = json.readTree(Base64.getUrlDecoder().decode(parts[1]));
        if (!bundleId.equals(t.path("bundleId").asString("")) || t.has("revocationDate")) {
            throw new IllegalStateException("Not a valid purchase for this app");
        }
        return new Purchase(t.path("originalTransactionId").asString(transactionId) + ":" + t.path("transactionId").asString(""),
                t.path("productId").asString(""), Instant.ofEpochMilli(t.path("expiresDate").asLong(0)));
    }

    private String token() {
        try {
            String pem = key.replace("\\n", "").replaceAll("-----[A-Z ]+-----|\\s", "");
            var ec = (ECPrivateKey) KeyFactory.getInstance("EC")
                    .generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(pem)));
            var now = Instant.now();
            var jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.ES256).keyID(keyId).type(JOSEObjectType.JWT).build(),
                    new JWTClaimsSet.Builder().issuer(issuer).audience("appstoreconnect-v1").claim("bid", bundleId)
                            .issueTime(Date.from(now)).expirationTime(Date.from(now.plusSeconds(600))).build());
            jwt.sign(new ECDSASigner(ec));
            return jwt.serialize();
        } catch (Exception e) {
            throw new IllegalStateException("Could not sign for the App Store", e);
        }
    }
}
