
package com.example.history_social_backend.modules.search.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.NullValuePropertyMappingStrategy;

import com.example.history_social_backend.modules.search.dto.response.TagSearchResponse;
import com.example.history_social_backend.modules.search.repository.TagSearchRepository.TagSearchProjection;

@Mapper(componentModel = "spring", nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
public interface TagSearchMapper {

    @Mapping(target = "tagId", source = "id")
    TagSearchResponse toResponse(TagSearchProjection projection);
}
