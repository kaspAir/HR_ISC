package org.teampulse.iam;

import java.util.UUID;

public record CurrentUser(UUID id, String username, String displayName) {
}
