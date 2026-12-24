package com.greenviya.market;

/** Hosted payment pages only: card and bank details never reach this application. */
public interface PaymentProvider {
    record Link(String id, String url) {}

    boolean configured();

    String name();

    Link createLink(long amountMinor, String reference, String description);

    /** True when the webhook body was signed with our secret. */
    boolean authentic(byte[] body, String signature);
}
