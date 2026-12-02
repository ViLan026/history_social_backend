package com.example.history_social_backend.modules.post.service;

import com.example.history_social_backend.core.exception.AppException;
import com.example.history_social_backend.core.exception.ErrorCode;
import com.example.history_social_backend.core.security.SecurityUtils;
import com.example.history_social_backend.modules.moderation.domain.ContentModerationHistory;
import com.example.history_social_backend.modules.moderation.domain.ModerationTargetType;
import com.example.history_social_backend.modules.moderation.repository.ContentModerationHistoryRepository;
import com.example.history_social_backend.modules.moderation.service.ModerationService;
import com.example.history_social_backend.modules.post.domain.Post;
import com.example.history_social_backend.modules.post.domain.PostStatus;
import com.example.history_social_backend.modules.post.dto.response.AdminPostDetailResponse;
import com.example.history_social_backend.modules.post.dto.response.AdminPostResponse;
import com.example.history_social_backend.modules.post.repository.PostRepository;
import com.example.history_social_backend.modules.report.domain.ReportTargetType;
import com.example.history_social_backend.modules.report.repository.ReportRepository;
import com.example.history_social_backend.modules.user.service.UserQueryService;
import lombok.RequiredArgsConstructor;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AdminPostService {

    private final PostRepository postRepository;
    private final ReportRepository reportRepository;
    private final UserQueryService userQueryService;
    private final ModerationService moderationService;

    @Transactional(readOnly = true)
    public Page<AdminPostResponse> getPosts(PostStatus status, Pageable pageable) {
        Page<Post> posts = status == null
                ? postRepository.findAllIncludingDeleted(pageable)
                : postRepository.findByStatus(status, pageable);

        return posts.map(this::toAdminPostResponse);
    }

    @Transactional(readOnly = true)
    public AdminPostDetailResponse getPostDetail(UUID postId) {
        Post post = postRepository.findPostIncludingDeleted(postId)
                .orElseThrow(() -> new AppException(ErrorCode.POST_NOT_FOUND));

        return AdminPostDetailResponse.builder()
                .id(post.getId())
                .title(post.getTitle())
                .content(post.getContent())
                .authorId(post.getAuthorId())
                .authorName(userQueryService.getUserNameIncludingDeleted(post.getAuthorId()))
                .status(post.getStatus())
                .commentCount(post.getCommentCount())
                .reactionCount(post.getReactionCount())
                .bookmarkCount(post.getBookmarkCount())
                .reportCount(getReportCount(post.getId()))
                .createdAt(post.getCreatedAt())
                .updatedAt(post.getUpdatedAt())
                .deletedAt(post.getDeletedAt())
                .build();
    }

    @Transactional
    public AdminPostDetailResponse updatePostStatus(UUID postId, PostStatus status, String reason) {
        validateAdminStatus(status);
        if (reason == null || reason.isBlank())
            throw new AppException(ErrorCode.POST_MODERATION_REASON_REQUIRED);

        Post post = postRepository.lockActiveById(postId).orElseThrow(() -> new AppException(ErrorCode.POST_NOT_FOUND));
        PostStatus oldStatus = post.getStatus();
        validateStatusTransition(oldStatus, status);

        moderationService.recordStatusChange(ModerationTargetType.POST, postId, oldStatus.name(), status.name(), reason);
        post.setStatus(status);
        postRepository.save(post);

        return getPostDetail(postId);
    }

    private void validateStatusTransition(PostStatus oldStatus, PostStatus newStatus) {
        boolean allowed = switch (oldStatus) {
            case DRAFT -> newStatus == PostStatus.PUBLISHED || newStatus == PostStatus.REJECTED;
            case PUBLISHED -> newStatus == PostStatus.REJECTED;
            case HIDDEN -> newStatus == PostStatus.PUBLISHED || newStatus == PostStatus.REJECTED;
            case REJECTED -> newStatus == PostStatus.PUBLISHED;
        };
        if (!allowed)
            throw new AppException(ErrorCode.INVALID_POST_STATUS_TRANSITION);
    }

    private AdminPostResponse toAdminPostResponse(Post post) {

        return AdminPostResponse.builder()
                .id(post.getId())
                .title(post.getTitle())
                .contentPreview(buildPreview(post.getContent()))
                .authorId(post.getAuthorId())
                .authorName(userQueryService.getUserNameIncludingDeleted(post.getAuthorId()))
                .status(post.getStatus())
                .commentCount(post.getCommentCount())
                .reactionCount(post.getReactionCount())
                .bookmarkCount(post.getBookmarkCount())
                .reportCount(getReportCount(post.getId()))
                .createdAt(post.getCreatedAt())
                .updatedAt(post.getUpdatedAt())
                .deletedAt(post.getDeletedAt())
                .build();
    }

    private Long getReportCount(UUID postId) {
        return reportRepository.countByTargetTypeAndTargetId(ReportTargetType.POST, postId);
    }

    private String buildPreview(String content) {
        if (content == null) {
            return "";
        }

        return content.length() > 300
                ? content.substring(0, 300) + "..."
                : content;
    }

    private void validateAdminStatus(PostStatus status) {
        if (status != PostStatus.PUBLISHED && status != PostStatus.REJECTED) {
            throw new AppException(ErrorCode.INVALID_POST_STATUS);
        }
    }

}
