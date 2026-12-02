package com.example.history_social_backend.modules.notification.event;

import java.util.UUID;

public record UserAccessRevokedEvent(UUID userId) {}