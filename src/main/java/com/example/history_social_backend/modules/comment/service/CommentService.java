package com.example.history_social_backend.modules.comment.service;

import com.example.history_social_backend.core.exception.AppException;
import com.example.history_social_backend.core.exception.ErrorCode;
import com.example.history_social_backend.core.security.SecurityUtils;
import com.example.history_social_backend.modules.comment.domain.Comment;
import com.example.history_social_backend.modules.comment.domain.CommentStatus;
import com.example.history_social_backend.modules.comment.dto.CommentRequest;
import com.example.history_social_backend.modules.comment.dto.CommentResponse;
import com.example.history_social_backend.modules.comment.mapper.CommentMapper;
import com.example.history_social_backend.modules.comment.repository.CommentRepository;

import com.example.history_social_backend.modules.post.dto.response.FeedPostResponse;
import com.example.history_social_backend.modules.post.service.PostQueryService;

import com.example.history_social_backend.modules.user.dto.response.UserReactionResponse;
import com.example.history_social_backend.modules.user.service.UserQueryService;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.context.ApplicationEventPublisher;
import com.example.history_social_backend.modules.notification.event.CommentCreatedEvent;
import com.example.history_social_backend.modules.notification.event.CommentRepliedEvent;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CommentService {

    private final PostQueryService postQueryService;
    private final CommentRepository commentRepository;
    private final UserQueryService userQueryService;
    private final CommentMapper commentMapper;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final CommentQueryService commentQueryService;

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

    @Transactional
    public String deleteComment(UUID commentId) {
        UUID authorId = SecurityUtils.getCurrentUserId();
        Comment comment = commentRepository.lockActiveById(commentId)
                .orElseThrow(() -> new AppException(ErrorCode.COMMENT_NOT_FOUND));

        boolean isAuthor = comment.getAuthorId().equals(authorId);
        boolean isAdmin = commentQueryService.isCurrentUserAdmin();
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






}
