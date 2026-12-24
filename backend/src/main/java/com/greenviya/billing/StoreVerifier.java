package com.greenviya.billing;

import java.time.Instant;

/** Confirms with an app store that a purchase is real. Implementations report when they are not set up. */
public interface StoreVerifier {
    record Purchase(String id, String productId, Instant expiresAt) {}

    String store();
    boolean configured();
    /** Throws when the store does not know the purchase or says it is not paid for. */
    Purchase verify(String token);
}
