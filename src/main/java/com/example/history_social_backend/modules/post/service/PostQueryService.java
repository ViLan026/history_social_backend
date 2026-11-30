package com.example.history_social_backend.modules.post.service;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Transactional;

import com.example.history_social_backend.core.exception.AppException;
import com.example.history_social_backend.core.exception.ErrorCode;
import com.example.history_social_backend.core.security.SecurityUtils;
import com.example.history_social_backend.modules.post.domain.Post;
import com.example.history_social_backend.modules.post.domain.PostStatus;
import com.example.history_social_backend.modules.post.dto.response.FeedPostResponse;
import com.example.history_social_backend.modules.post.mapper.PostMapper;
import com.example.history_social_backend.modules.post.repository.PostRepository;
import com.example.history_social_backend.modules.report.dto.response.TargetPreviewResponse;
import com.example.history_social_backend.modules.user.dto.response.UserReactionResponse;
import com.example.history_social_backend.modules.user.service.UserQueryService;

import org.springframework.stereotype.Service;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.Comparator;
import java.util.List;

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

    @Transactional
    public void lockActivePost(UUID id) {
        postRepository.lockActiveById(id)
                .orElseThrow(() -> new AppException(ErrorCode.POST_NOT_FOUND));
    }

    @Transactional
    public FeedPostResponse getPostById(UUID id) {
        Post post = postRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new AppException(ErrorCode.POST_NOT_FOUND));

        UserReactionResponse authorSummary = userQueryService.getUserInfo(post.getAuthorId());

        FeedPostResponse response = postMapper.toFeedPostResponse(post);
        response.setAuthor(authorSummary);

        return response;
    }

    @Transactional(readOnly = true)
    public Page<FeedPostResponse> getPublishedPosts(Pageable pageable) {

        Page<Post> posts = postRepository.findByStatusAndDeletedAtIsNull(
                PostStatus.PUBLISHED,
                pageable);

        if (posts.isEmpty()) {
            return posts.map(postMapper::toFeedPostResponse);
        }

        UUID currentUserId = SecurityUtils.getCurrentUserId();

        Set<UUID> authorIds = posts.getContent()
                .stream()
                .map(Post::getAuthorId)
                .collect(Collectors.toSet());

        Map<UUID, UserReactionResponse> userMap = userQueryService.getUserReactionInfoMap(authorIds);

        Set<UUID> postIds = posts.getContent()
                .stream()
                .map(Post::getId)
                .collect(Collectors.toSet());

        Set<UUID> postIdsHavingFactCheck = postFactCheckClaimRepository.findPostIdsHavingFactCheck(postIds);

        List<FeedPostResponse> rankedContent = posts.getContent()
                .stream()
                .map(post -> {
                    FeedPostResponse response = postMapper.toFeedPostResponse(post);
                    enrichFactCheckFlag(response, postIdsHavingFactCheck);

                    UserReactionResponse authorSummary = userMap.get(post.getAuthorId());

                    response.setAuthor(authorSummary);

                    double finalScore = feedRankingService.calculateFeedScore(post, currentUserId);
                    response.setRankingScore(finalScore);

                    return response;
                })
                .sorted(
                        Comparator.comparingDouble(
                                FeedPostResponse::getRankingScore).reversed())
                .toList();

        return new PageImpl<>(
                rankedContent,
                pageable,
                posts.getTotalElements());
    }

    @Transactional(readOnly = true)
    public Page<FeedPostResponse> getPostsByAuthor(UUID authorId, Pageable pageable) {
        Page<Post> posts = postRepository.findByAuthorIdAndStatusAndDeletedAtIsNull(authorId, PostStatus.PUBLISHED, pageable);
        if (posts.isEmpty()) {
            return posts.map(postMapper::toFeedPostResponse);
        }

        UserReactionResponse authorSummary = userQueryService.getUserInfo(authorId);

        Set<UUID> postIds = posts.getContent()
                .stream()
                .map(Post::getId)
                .collect(Collectors.toSet());

        Set<UUID> postIdsHavingFactCheck = postFactCheckClaimRepository.findPostIdsHavingFactCheck(postIds);

        return posts.map(post -> {
            FeedPostResponse response = postMapper.toFeedPostResponse(post);
            enrichFactCheckFlag(response, postIdsHavingFactCheck);
            response.setAuthor(authorSummary);
            return response;
        });
    }

    @Transactional(readOnly = true)
    public Page<FeedPostResponse> searchPosts(String keyword, Pageable pageable) {
        return postRepository.searchByKeyword(keyword, pageable)
                .map(postMapper::toFeedPostResponse);
    }

    @Transactional(readOnly = true)
    public TargetPreviewResponse getPostPreviewForModeration(UUID postId) {
        // Tìm post bao gồm cả bài đã bị xóa mềm (cho admin review)
        Post post = postRepository.findPostIncludingDeleted(postId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy bài viết với ID: " + postId));

        if (post == null) {
            return null; // Post đã bị xóa hoàn toàn hoặc không tồn tại
        }

        // Lấy thông tin author
        String authorName = userQueryService.getUserNameIncludingDeleted(post.getAuthorId());

        // Tạo preview content (giới hạn 500 ký tự)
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

    @Transactional(readOnly = true)
    public Page<FeedPostResponse> getPublicPublishedPosts(Pageable pageable) {

        Page<Post> posts = postRepository.findByStatusAndDeletedAtIsNull(
                PostStatus.PUBLISHED,
                pageable);

        if (posts.isEmpty()) {
            return posts.map(postMapper::toFeedPostResponse);
        }

        Set<UUID> authorIds = posts.getContent()
                .stream()
                .map(Post::getAuthorId)
                .collect(Collectors.toSet());

        Map<UUID, UserReactionResponse> userMap = userQueryService.getUserReactionInfoMap(authorIds);

        Set<UUID> postIds = posts.getContent()
                .stream()
                .map(Post::getId)
                .collect(Collectors.toSet());

        Set<UUID> postIdsHavingFactCheck = postFactCheckClaimRepository.findPostIdsHavingFactCheck(postIds);

        List<FeedPostResponse> rankedContent = posts.getContent()
                .stream()
                .map(post -> {
                    FeedPostResponse response = postMapper.toFeedPostResponse(post);
                    enrichFactCheckFlag(response, postIdsHavingFactCheck);

                    response.setAuthor(userMap.get(post.getAuthorId()));

                    double finalScore = feedRankingService.calculateFeedScore(
                            post,
                            null);

                    response.setRankingScore(finalScore);

                    return response;
                })
                .sorted(
                        Comparator.comparingDouble(
                                FeedPostResponse::getRankingScore).reversed())
                .toList();

        return new PageImpl<>(
                rankedContent,
                pageable,
                posts.getTotalElements());
    }

    @Transactional(readOnly = true)
    public Page<FeedPostResponse> getMyPosts(Pageable pageable) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();

        Page<Post> posts = postRepository.findByAuthorIdAndStatusInAndDeletedAtIsNull(
                currentUserId,
                List.of(
                        PostStatus.DRAFT,
                        PostStatus.PUBLISHED,
                        PostStatus.HIDDEN,
                        PostStatus.FLAGGED,
                        PostStatus.REJECTED),
                pageable);

        if (posts.isEmpty()) {
            return posts.map(postMapper::toFeedPostResponse);
        }

        UserReactionResponse authorSummary = userQueryService.getUserInfo(currentUserId);

        Set<UUID> postIds = posts.getContent()
                .stream()
                .map(Post::getId)
                .collect(Collectors.toSet());

        Set<UUID> postIdsHavingFactCheck = postFactCheckClaimRepository.findPostIdsHavingFactCheck(postIds);

        return posts.map(post -> {
            FeedPostResponse response = postMapper.toFeedPostResponse(post);
            enrichFactCheckFlag(response, postIdsHavingFactCheck);
            response.setAuthor(authorSummary);
            return response;
        });
    }

    @Transactional
    public void increaseCommentCount(UUID postId) {
        int updated = postRepository.incrementCommentCount(postId);
        if (updated != 1) throw new AppException(ErrorCode.POST_NOT_FOUND);
    }

    @Transactional
    public void decreaseCommentCount(UUID postId) {
        int updated = postRepository.decrementCommentCount(postId);
        if (updated != 1) throw new AppException(ErrorCode.POST_NOT_FOUND);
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
        if (status != PostStatus.PUBLISHED
                && status != PostStatus.FLAGGED
                && status != PostStatus.REJECTED) {
            throw new AppException(ErrorCode.INVALID_POST_STATUS);
        }

        Post post = postRepository.findActiveById(postId)
                .orElseThrow(() -> new AppException(ErrorCode.POST_NOT_FOUND));

        post.setStatus(status);
        postRepository.save(post);
    }

    @Transactional
    public void rejectPostByAdmin(UUID postId) {
        updatePostStatusByAdmin(postId, PostStatus.REJECTED);
    }

    private void enrichFactCheckFlag(FeedPostResponse response, Set<UUID> postIdsHavingFactCheck) {
        response.setHasFactCheck(postIdsHavingFactCheck.contains(response.getPostId()));
    }

}
