
package com.example.history_social_backend.modules.search.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.example.history_social_backend.modules.user.dto.response.UserReactionResponse;

import lombok.AccessLevel;
import lombok.Builder;
import lombok.Value;
import lombok.experimental.FieldDefaults;

@Value
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PostSearchResponse {
    UUID postId;
    String title;
    String excerpt;
    Long reactionCount;
    Long commentCount;
    Long bookmarkCount;
    Instant createdAt;
    UserReactionResponse author;
}
