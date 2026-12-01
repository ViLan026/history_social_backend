
package com.example.history_social_backend.modules.post.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;

import lombok.Builder;
import lombok.Value;

@Value
@Builder
public class PostVersionResponse {
    UUID id;
    UUID postId;
    Integer versionNumber;
    UUID editorId;
    String title;
    String content;
    JsonNode mediaSnapshot;
    JsonNode sourcesSnapshot;
    JsonNode tagsSnapshot;
    Instant createdAt;
}
