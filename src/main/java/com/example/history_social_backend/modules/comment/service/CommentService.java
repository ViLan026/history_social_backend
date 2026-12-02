package com.example.history_social_backend.modules.comment.service;

import com.example.history_social_backend.common.response.PageResponse;
import com.example.history_social_backend.core.exception.AppException;
import com.example.history_social_backend.core.exception.ErrorCode;
import com.example.history_social_backend.core.security.SecurityUtils;
import com.example.history_social_backend.modules.comment.domain.Comment;
import com.example.history_social_backend.modules.comment.domain.CommentStatus;
import com.example.history_social_backend.modules.comment.dto.CommentRequest;
import com.example.history_social_backend.modules.comment.dto.CommentResponse;
import com.example.history_social_backend.modules.comment.mapper.CommentMapper;
import com.example.history_social_backend.modules.comment.repository.CommentRepository;
import com.example.history_social_backend.modules.moderation.domain.ModerationTargetType;
import com.example.history_social_backend.modules.moderation.service.ModerationService;
import com.example.history_social_backend.modules.post.dto.response.FeedPostResponse;
import com.example.history_social_backend.modules.post.service.PostQueryService;
import com.example.history_social_backend.modules.report.dto.response.TargetPreviewResponse;
import com.example.history_social_backend.modules.user.dto.response.UserReactionResponse;
import com.example.history_social_backend.modules.user.service.UserQueryService;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.context.ApplicationEventPublisher;
import com.example.history_social_backend.modules.notification.event.CommentCreatedEvent;
import com.example.history_social_backend.modules.notification.event.CommentRepliedEvent;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CommentService {

    private final PostQueryService postQueryService;
    private final CommentRepository commentRepository;
    private final UserQueryService userQueryService;
    private final CommentMapper commentMapper;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final ModerationService moderationService;

    @Transactional
    public CommentResponse createComment(CommentRequest request) {
        UUID authorId = SecurityUtils.getCurrentUserId();
        UUID postId = request.getPostId();

        postQueryService.lockActivePost(postId);

        Comment parentComment = null;

        if (request.getParentId() != null) {
            parentComment = commentRepository.findById(request.getParentId())
                    .orElseThrow(() -> new AppException(ErrorCode.COMMENT_NOT_FOUND));

            if (parentComment.getDeletedAt() != null
                    || parentComment.getStatus() != CommentStatus.VISIBLE
                    || !postId.equals(parentComment.getPostId())) {
                throw new AppException(ErrorCode.COMMENT_NOT_FOUND);
            }
        }

        Comment comment = new Comment();
        comment.setPostId(postId);
        comment.setAuthorId(authorId);
        comment.setParentId(request.getParentId());
        comment.setContent(request.getContent());

        comment.validateContent();

        Comment savedComment = commentRepository.save(comment);

        postQueryService.increaseCommentCount(postId);

        FeedPostResponse post = postQueryService.getPostById(postId);
        UUID postOwnerId = post.getAuthor().getUserId();

        UserReactionResponse actorProfile = userQueryService.getUserInfo(authorId);
        String senderName = actorProfile.getDisplayName();

        if (parentComment == null) {
            publishCommentNotification(
                    postId,
                    savedComment.getId(),
                    authorId,
                    postOwnerId,
                    senderName);
        } else {
            UUID parentCommentAuthorId = parentComment.getAuthorId();

            publishReplyNotification(
                    postId,
                    parentComment.getId(),
                    savedComment.getId(),
                    authorId,
                    parentCommentAuthorId,
                    senderName);

            publishCommentNotificationToPostOwnerAfterReply(
                    postId,
                    savedComment.getId(),
                    authorId,
                    postOwnerId,
                    parentCommentAuthorId,
                    senderName);
        }

        return commentMapper.toResponse(savedComment);
    }

    private void publishCommentNotification(
            UUID postId,
            UUID commentId,
            UUID actorId,
            UUID postOwnerId,
            String senderName) {
        if (postOwnerId == null || postOwnerId.equals(actorId)) {
            return;
        }

        applicationEventPublisher.publishEvent(
                CommentCreatedEvent.builder()
                        .postId(postId)
                        .commentId(commentId)
                        .actorId(actorId)
                        .recipientId(postOwnerId)
                        .senderName(senderName)
                        .build());
    }

    private void publishReplyNotification(
            UUID postId,
            UUID parentCommentId,
            UUID replyCommentId,
            UUID actorId,
            UUID parentCommentAuthorId,
            String senderName) {
        if (parentCommentAuthorId == null || parentCommentAuthorId.equals(actorId)) {
            return;
        }

        applicationEventPublisher.publishEvent(
                CommentRepliedEvent.builder()
                        .postId(postId)
                        .parentCommentId(parentCommentId)
                        .replyCommentId(replyCommentId)
                        .actorId(actorId)
                        .recipientId(parentCommentAuthorId)
                        .senderName(senderName)
                        .build());
    }

    private void publishCommentNotificationToPostOwnerAfterReply(
            UUID postId,
            UUID replyCommentId,
            UUID actorId,
            UUID postOwnerId,
            UUID parentCommentAuthorId,
            String senderName) {
        if (postOwnerId == null) {
            return;
        }

        if (postOwnerId.equals(actorId)) {
            return;
        }

        if (postOwnerId.equals(parentCommentAuthorId)) {
            return;
        }

        applicationEventPublisher.publishEvent(
                CommentCreatedEvent.builder()
                        .postId(postId)
                        .commentId(replyCommentId)
                        .actorId(actorId)
                        .recipientId(postOwnerId)
                        .senderName(senderName)
                        .build());
    }

    @Transactional(readOnly = true)
    public PageResponse<CommentResponse> getCommentsByPostId(UUID postId, int page, int size) {

        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));

        Page<Comment> commentPage = commentRepository.findByPostIdAndStatus(postId, CommentStatus.VISIBLE, pageable);

        // Lấy toàn bộ authorId trong page hiện tại
        Set<UUID> authorIds = commentPage.getContent()
                .stream()
                .map(Comment::getAuthorId)
                .collect(Collectors.toSet());

        // Query 1 lần
        Map<UUID, UserReactionResponse> userMap = userQueryService.getUserReactionInfoMap(authorIds);

        Page<CommentResponse> responsePage = commentPage.map(comment -> {

            CommentResponse response = commentMapper.toResponse(comment);

            UserReactionResponse userInfo = userMap.get(comment.getAuthorId());

            if (userInfo != null) {
                response.setAuthorName(userInfo.getDisplayName());
                response.setAuthorAvatarUrl(userInfo.getAvatarUrl());
            }

            return response;
        });

        return PageResponse.from(responsePage);
    }

    @Transactional
    public String deleteComment(UUID commentId) {
        UUID authorId = SecurityUtils.getCurrentUserId();
        Comment comment = commentRepository.lockActiveById(commentId)
                .orElseThrow(() -> new AppException(ErrorCode.COMMENT_NOT_FOUND));

        boolean isAuthor = comment.getAuthorId().equals(authorId);
        boolean isAdmin = isCurrentUserAdmin();
        if (!isAuthor && !isAdmin) {
            throw new AppException(ErrorCode.DELETE_COMMENT_FORBIDDEN);
        }

        boolean wasVisible = comment.getStatus() == CommentStatus.VISIBLE;
        comment.markAsDeleted();

        if (wasVisible) {
            postQueryService.decreaseCommentCount(comment.getPostId());
        }

        return "success";
    }

    @Transactional(readOnly = true)
    public UUID getPostIdByCommentId(UUID commentId) {
        return commentRepository.findByIdAndStatusAndActivePost(commentId, CommentStatus.VISIBLE)
                .orElseThrow(() -> new AppException(ErrorCode.COMMENT_NOT_FOUND))
                .getPostId();
    }

    private boolean isCurrentUserAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
    }

    public boolean existsById(UUID id) {
        return commentRepository.existsById(id);
    }

    @Transactional(readOnly = true)
    public TargetPreviewResponse getCommentPreviewForModeration(UUID commentId) {
        CommentRepository.CommentProjection projection = commentRepository.findByIdIncludingDeleted(commentId)
                .orElse(null);

        if (projection == null) {
            return null;
        }

        String authorName = userQueryService.getUserNameIncludingDeleted(projection.getAuthorId());
        String content = projection.getContent();
        String contentPreview = content != null && content.length() > 300 ? content.substring(0, 300) + "..." : content;

        return TargetPreviewResponse.builder()
                .id(projection.getId())
                .content(contentPreview)
                .authorId(projection.getAuthorId())
                .authorName(authorName)
                .isDeleted(projection.getDeletedAt() != null)
                .isHiddenByAdmin(CommentStatus.HIDDEN.name().equals(projection.getStatus()))
                .isHiddenByAuthor(false)
                .build();
    }

    @Transactional
    public void deleteCommentByAdmin(UUID commentId) {
        Comment comment = commentRepository.lockActiveById(commentId)
                .orElseThrow(() -> new AppException(ErrorCode.COMMENT_NOT_FOUND));

        boolean wasVisible = comment.getStatus() == CommentStatus.VISIBLE;
        comment.markAsDeleted();

        if (wasVisible) {
            postQueryService.decreaseCommentCount(comment.getPostId());
        }
    }

    @Transactional
    public void hideCommentByAdmin(UUID commentId, String reason) {
        Comment comment = commentRepository.lockActiveById(commentId)
                .orElseThrow(() -> new AppException(ErrorCode.COMMENT_NOT_FOUND));

        if (comment.getStatus() == CommentStatus.HIDDEN) {
            throw new AppException(ErrorCode.INVALID_MODERATION_STATUS_CHANGE);
        }

        moderationService.recordStatusChange(ModerationTargetType.COMMENT, commentId, comment.getStatus().name(),
                CommentStatus.HIDDEN.name(), reason);
        comment.setStatus(CommentStatus.HIDDEN);
        postQueryService.decreaseCommentCount(comment.getPostId());
    }

    @Transactional
    public void showCommentByAdmin(UUID commentId, String reason) {
        Comment comment = commentRepository.lockActiveById(commentId)
                .orElseThrow(() -> new AppException(ErrorCode.COMMENT_NOT_FOUND));

        if (comment.getStatus() == CommentStatus.VISIBLE) {
            throw new AppException(ErrorCode.INVALID_MODERATION_STATUS_CHANGE);
        }

        moderationService.recordStatusChange(ModerationTargetType.COMMENT, commentId, comment.getStatus().name(),
                CommentStatus.VISIBLE.name(), reason);
        comment.setStatus(CommentStatus.VISIBLE);
        postQueryService.increaseCommentCount(comment.getPostId());
    }

}
