package com.greenviya.common;

import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Ids, not emails: addresses are not verified, so an email could be claimed by someone else. */
@Component
public class Admins {
    private final Set<UUID> ids;

    public Admins(AppProperties props) {
        this.ids = Arrays.stream((props.adminUserIds() == null ? "" : props.adminUserIds()).split(","))
                .map(String::trim).filter(s -> !s.isEmpty()).map(UUID::fromString).collect(Collectors.toSet());
    }

    public boolean is(UUID userId) { return ids.contains(userId); }
}
