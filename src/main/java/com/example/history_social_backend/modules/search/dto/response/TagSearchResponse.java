
package com.example.history_social_backend.modules.search.dto.response;

import java.util.UUID;

import lombok.AccessLevel;
import lombok.Builder;
import lombok.Value;
import lombok.experimental.FieldDefaults;

@Value
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class TagSearchResponse {
    UUID tagId;
    String name;
    Long postCount;
}
