
package com.example.history_social_backend.modules.post.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.example.history_social_backend.modules.post.domain.PostStatus;
import com.example.history_social_backend.modules.post.domain.PostType;

import lombok.AccessLevel;
import lombok.Builder;
import lombok.Value;
import lombok.experimental.FieldDefaults;

@Value
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PostResponse {

    UUID id;
    String title;
    String content;
    UUID authorId;
    PostStatus status;
    PostType postType;
    List<PostMediaResponse> mediaList;
    Set<PostSourceResponse> sources;
    Set<TagResponse> tags;
    Instant createdAt;
    Instant updatedAt;
}
