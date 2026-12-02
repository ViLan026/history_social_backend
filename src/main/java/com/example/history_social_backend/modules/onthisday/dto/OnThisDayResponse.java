
package com.example.history_social_backend.modules.onthisday.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.example.history_social_backend.modules.post.domain.PostStatus;
import com.example.history_social_backend.modules.post.dto.response.PostMediaResponse;
import com.example.history_social_backend.modules.post.dto.response.PostSourceResponse;
import com.example.history_social_backend.modules.post.dto.response.TagResponse;

import lombok.*;
import lombok.experimental.FieldDefaults;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class OnThisDayResponse {

    UUID id;
    LocalDate eventDate;
    UUID discussionPostId;
    UUID authorId;
    String title;
    String description;
    PostStatus status;
    Long reactionCount;
    Long commentCount;
    Long bookmarkCount;
    List<PostMediaResponse> mediaList;
    Set<PostSourceResponse> sources;
    Set<TagResponse> tags;
    Instant createdAt;
    Instant updatedAt;
}
