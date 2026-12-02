
package com.example.history_social_backend.modules.search.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.NullValuePropertyMappingStrategy;

import com.example.history_social_backend.modules.search.dto.response.UserSearchResponse;
import com.example.history_social_backend.modules.search.repository.UserSearchRepository.UserSearchProjection;

@Mapper(componentModel = "spring", nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
public interface UserSearchMapper {

    @Mapping(target = "userId", source = "userId")
    UserSearchResponse toResponse(UserSearchProjection projection);
}
