package com.example.history_social_backend.modules.comment.service;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.history_social_backend.core.exception.AppException;
import com.example.history_social_backend.core.exception.ErrorCode;
import com.example.history_social_backend.modules.comment.domain.Comment;
import com.example.history_social_backend.modules.comment.domain.CommentStatus;
import com.example.history_social_backend.modules.comment.repository.CommentRepository;
import com.example.history_social_backend.modules.moderation.domain.ModerationTargetType;
import com.example.history_social_backend.modules.moderation.service.ModerationService;
import com.example.history_social_backend.modules.post.service.PostQueryService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AdminCommentService {

    private final PostQueryService postQueryService;
    private final CommentRepository commentRepository;
    private final ModerationService moderationService;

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

    // @Transactional
    // public void deleteCommentByAdmin(UUID commentId) {
    //     Comment comment = commentRepository.lockActiveById(commentId)
    //             .orElseThrow(() -> new AppException(ErrorCode.COMMENT_NOT_FOUND));

    //     boolean wasVisible = comment.getStatus() == CommentStatus.VISIBLE;
    //     comment.markAsDeleted();

    //     if (wasVisible) {
    //         postQueryService.decreaseCommentCount(comment.getPostId());
    //     }
    // }

    

}
