package com.ds03.identity.event;

import com.ds03.identity.user.UserRole;
import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

public record UserRegisteredEvent(
        UUID eventId,
        String correlationId,
        UUID userId,
        String fullName,
        String email,
        UserRole role,
        Instant occurredAt) implements Serializable {
}
