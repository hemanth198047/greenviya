package com.greenviya.ai;

import java.util.List;

public interface AiProvider {
    record Turn(String role, String text) {}
    record Request(String system, List<Turn> turns, byte[] jpeg) {}
    record Reply(String text, Integer inputTokens, Integer outputTokens) {}

    String id();

    /** An image, when present, belongs to the last turn. */
    Reply complete(Request request, com.greenviya.common.AppProperties.Ai config);
}
