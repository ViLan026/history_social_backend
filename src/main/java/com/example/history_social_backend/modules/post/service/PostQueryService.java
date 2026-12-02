
package com.example.history_social_backend.modules.post.service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.history_social_backend.core.exception.AppException;
import com.example.history_social_backend.core.exception.ErrorCode;
import com.example.history_social_backend.core.security.SecurityUtils;
import com.example.history_social_backend.modules.post.domain.Post;
import com.example.history_social_backend.modules.post.domain.PostStatus;
import com.example.history_social_backend.modules.post.domain.PostType;
import com.example.history_social_backend.modules.post.dto.response.FeedPostResponse;
import com.example.history_social_backend.modules.post.mapper.PostMapper;
import com.example.history_social_backend.modules.post.repository.PostRepository;
import com.example.history_social_backend.modules.report.dto.response.TargetPreviewResponse;
import com.example.history_social_backend.modules.user.dto.response.UserReactionResponse;
import com.example.history_social_backend.modules.user.service.UserQueryService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class PostQueryService {

    private final PostRepository postRepository;
    private final PostMapper postMapper;
    private final UserQueryService userQueryService;
    private final FeedRankingService feedRankingService;

    public boolean existsById(UUID id) {
        return postRepository.existsActiveById(id);
    }

    public UUID getAuthorIdByPostId(UUID postId) {
        return postRepository.findAuthorIdById(postId)
                .orElseThrow(() -> new AppException(ErrorCode.POST_NOT_FOUND));
    }

    @Transactional
    public void lockActivePost(UUID id) {
        postRepository.lockActiveById(id)
                .orElseThrow(() -> new AppException(ErrorCode.POST_NOT_FOUND));
    }

    @Transactional(readOnly = true)
    public FeedPostResponse getPostById(UUID id) {
        Post post = postRepository.findActiveDetailsByIdAndPostType(id, PostType.USER)
                .orElseThrow(() -> new AppException(ErrorCode.POST_NOT_FOUND));

        UUID currentUserId = SecurityUtils.getCurrentUserIdOrNull();
        boolean isAuthor = currentUserId != null && post.getAuthorId().equals(currentUserId);
        boolean canViewAll = SecurityUtils.hasAuthority("POST_VIEW_ALL");

        if (post.getStatus() != PostStatus.PUBLISHED && !isAuthor && !canViewAll) {
            throw new AppException(ErrorCode.POST_NOT_FOUND);
        }

        UserReactionResponse authorSummary = userQueryService.getUserInfo(post.getAuthorId());
        FeedPostResponse response = postMapper.toFeedPostResponse(post);
        response.setAuthor(authorSummary);
        return response;
    }

    @Transactional(readOnly = true)
    public Page<FeedPostResponse> getPublishedPosts(Pageable pageable) {
        Page<Post> posts = postRepository.findByStatusAndPostTypeAndDeletedAtIsNull(
                PostStatus.PUBLISHED, PostType.USER, pageable);

        if (posts.isEmpty()) {
            return posts.map(postMapper::toFeedPostResponse);
        }

        UUID currentUserId = SecurityUtils.getCurrentUserId();
        Set<UUID> authorIds = posts.getContent().stream()
                .map(Post::getAuthorId)
                .collect(Collectors.toSet());

        Map<UUID, UserReactionResponse> userMap = userQueryService.getUserReactionInfoMap(authorIds);

        List<FeedPostResponse> rankedContent = posts.getContent().stream()
                .map(post -> {
                    FeedPostResponse response = postMapper.toFeedPostResponse(post);
                    response.setAuthor(userMap.get(post.getAuthorId()));
                    response.setRankingScore(feedRankingService.calculateFeedScore(post, currentUserId));
                    return response;
                })
                .sorted(Comparator.comparingDouble(FeedPostResponse::getRankingScore).reversed())
                .toList();

        return new PageImpl<>(rankedContent, pageable, posts.getTotalElements());
    }

    @Transactional(readOnly = true)
    public Page<FeedPostResponse> getPublicPublishedPosts(Pageable pageable) {
        Page<Post> posts = postRepository.findByStatusAndPostTypeAndDeletedAtIsNull(
                PostStatus.PUBLISHED, PostType.USER, pageable);

        if (posts.isEmpty()) {
            return posts.map(postMapper::toFeedPostResponse);
        }

        Set<UUID> authorIds = posts.getContent().stream()
                .map(Post::getAuthorId)
                .collect(Collectors.toSet());

        Map<UUID, UserReactionResponse> userMap = userQueryService.getUserReactionInfoMap(authorIds);

        List<FeedPostResponse> rankedContent = posts.getContent().stream()
                .map(post -> {
                    FeedPostResponse response = postMapper.toFeedPostResponse(post);
                    response.setAuthor(userMap.get(post.getAuthorId()));
                    response.setRankingScore(feedRankingService.calculateFeedScore(post, null));
                    return response;
                })
                .sorted(Comparator.comparingDouble(FeedPostResponse::getRankingScore).reversed())
                .toList();

        return new PageImpl<>(rankedContent, pageable, posts.getTotalElements());
    }

    @Transactional(readOnly = true)
    public Page<FeedPostResponse> getPostsByAuthor(UUID authorId, Pageable pageable) {
        Page<Post> posts = postRepository.findByAuthorIdAndStatusAndPostTypeAndDeletedAtIsNull(
                authorId, PostStatus.PUBLISHED, PostType.USER, pageable);

        if (posts.isEmpty()) {
            return posts.map(postMapper::toFeedPostResponse);
        }

        UserReactionResponse authorSummary = userQueryService.getUserInfo(authorId);
        return posts.map(post -> {
            FeedPostResponse response = postMapper.toFeedPostResponse(post);
            response.setAuthor(authorSummary);
            return response;
        });
    }

    @Transactional(readOnly = true)
    public Page<FeedPostResponse> getMyPosts(Pageable pageable) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();

        Page<Post> posts = postRepository.findByAuthorIdAndStatusInAndPostTypeAndDeletedAtIsNull(
                currentUserId,
                List.of(PostStatus.DRAFT, PostStatus.PUBLISHED, PostStatus.HIDDEN, PostStatus.REJECTED),
                PostType.USER,
                pageable);

        if (posts.isEmpty()) {
            return posts.map(postMapper::toFeedPostResponse);
        }

        UserReactionResponse authorSummary = userQueryService.getUserInfo(currentUserId);
        return posts.map(post -> {
            FeedPostResponse response = postMapper.toFeedPostResponse(post);
            response.setAuthor(authorSummary);
            return response;
        });
    }

    @Transactional(readOnly = true)
    public TargetPreviewResponse getPostPreviewForModeration(UUID postId) {
        Post post = postRepository.findPostIncludingDeleted(postId)
                .orElseThrow(() -> new AppException(ErrorCode.POST_NOT_FOUND));

        String authorName = userQueryService.getUserNameIncludingDeleted(post.getAuthorId());
        String contentPreview = post.getContent();

        if (contentPreview != null && contentPreview.length() > 500) {
            contentPreview = contentPreview.substring(0, 500) + "...";
        }

        return TargetPreviewResponse.builder()
                .id(post.getId())
                .content(contentPreview)
                .authorId(post.getAuthorId())
                .authorName(authorName)
                .targetStatus(post.getStatus().name())
                .isDeleted(post.getDeletedAt() != null)
                .isHiddenByAdmin(false)
                .isHiddenByAuthor(post.getStatus() == PostStatus.DRAFT || post.getStatus() == PostStatus.HIDDEN)
                .build();
    }

    @Transactional
    public void increaseCommentCount(UUID postId) {
        if (postRepository.incrementCommentCount(postId) != 1) {
            throw new AppException(ErrorCode.POST_NOT_FOUND);
        }
    }

    @Transactional
    public void decreaseCommentCount(UUID postId) {
        if (postRepository.decrementCommentCount(postId) != 1) {
            throw new AppException(ErrorCode.POST_NOT_FOUND);
        }
    }

    @Transactional
    public void increaseReactionCount(UUID postId) {
        postRepository.incrementReactionCount(postId);
    }

    @Transactional
    public void decreaseReactionCount(UUID postId) {
        postRepository.decrementReactionCount(postId);
    }

    @Transactional
    public void updatePostStatusByAdmin(UUID postId, PostStatus status) {
        if (status != PostStatus.PUBLISHED && status != PostStatus.REJECTED) {
            throw new AppException(ErrorCode.INVALID_POST_STATUS);
        }

        Post post = postRepository.findActiveById(postId)
                .orElseThrow(() -> new AppException(ErrorCode.POST_NOT_FOUND));

        if (post.getPostType() != PostType.USER) {
            throw new AppException(ErrorCode.POST_NOT_FOUND);
        }

        post.setStatus(status);
        postRepository.save(post);
    }

    @Transactional
    public void rejectPostByAdmin(UUID postId) {
        updatePostStatusByAdmin(postId, PostStatus.REJECTED);
    }
}
