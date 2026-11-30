package com.example.history_social_backend.modules.notification.dto;

import com.example.history_social_backend.modules.notification.domain.NotificationType;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.Instant;
import java.util.UUID;

@Builder
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class NotificationResponse {
    UUID id;
    UUID actorId;
    UUID referenceId;
    UUID recipientId;
    NotificationType type;
    String content;
    boolean read;
    Instant createdAt;
}