
package com.example.history_social_backend.modules.search.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.NullValuePropertyMappingStrategy;

import com.example.history_social_backend.modules.search.dto.response.PostSearchResponse;
import com.example.history_social_backend.modules.search.repository.PostSearchRepository.PostSearchProjection;
import com.example.history_social_backend.modules.user.dto.response.UserReactionResponse;

@Mapper(
    componentModel = "spring",
    nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE
)
public interface PostSearchMapper {

    @Mapping(target = "postId", source = "id")
    @Mapping(target = "author", source = ".")
    PostSearchResponse toResponse(PostSearchProjection projection);

    @Mapping(target = "userId", source = "authorId")
    UserReactionResponse toAuthorResponse(PostSearchProjection projection);
}
