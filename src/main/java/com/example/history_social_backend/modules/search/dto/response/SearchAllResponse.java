
package com.example.history_social_backend.modules.search.dto.response;

import java.util.List;

import lombok.AccessLevel;
import lombok.Builder;
import lombok.Value;
import lombok.experimental.FieldDefaults;

@Value
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class SearchAllResponse {
    List<PostSearchResponse> posts;
    List<UserSearchResponse> users;
    List<TagSearchResponse> tags;
}
