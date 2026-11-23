package com.ds03.identity.auth;

import com.ds03.identity.user.UserRole;
import java.util.UUID;

public record AuthResponse(UUID userId, String fullName, String email, UserRole role, String accessToken) {
}
