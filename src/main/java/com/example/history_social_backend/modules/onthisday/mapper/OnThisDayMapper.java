
package com.example.history_social_backend.modules.onthisday.mapper;

import java.util.List;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import com.example.history_social_backend.modules.onthisday.domain.OnThisDay;
import com.example.history_social_backend.modules.onthisday.dto.OnThisDayResponse;
import com.example.history_social_backend.modules.post.mapper.PostMapper;

@Mapper(componentModel = "spring", uses = PostMapper.class)
public interface OnThisDayMapper {

    @Mapping(source = "discussionPost.id", target = "discussionPostId")
    @Mapping(source = "discussionPost.authorId", target = "authorId")
    @Mapping(source = "discussionPost.title", target = "title")
    @Mapping(source = "discussionPost.content", target = "description")
    @Mapping(source = "discussionPost.status", target = "status")
    @Mapping(source = "discussionPost.reactionCount", target = "reactionCount")
    @Mapping(source = "discussionPost.commentCount", target = "commentCount")
    @Mapping(source = "discussionPost.bookmarkCount", target = "bookmarkCount")
    @Mapping(source = "discussionPost.mediaList", target = "mediaList")
    @Mapping(source = "discussionPost.sources", target = "sources")
    @Mapping(source = "discussionPost.postTags", target = "tags")
    @Mapping(source = "discussionPost.createdAt", target = "createdAt")
    @Mapping(source = "discussionPost.updatedAt", target = "updatedAt")
    OnThisDayResponse toResponse(OnThisDay entity);

    List<OnThisDayResponse> toResponseList(List<OnThisDay> entities);
}
