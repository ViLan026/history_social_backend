package com.example.history_social_backend.modules.comment.service;

import lombok.RequiredArgsConstructor;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.history_social_backend.common.response.PageResponse;
import com.example.history_social_backend.core.exception.AppException;
import com.example.history_social_backend.core.exception.ErrorCode;
import com.example.history_social_backend.modules.comment.domain.Comment;
import com.example.history_social_backend.modules.comment.domain.CommentStatus;
import com.example.history_social_backend.modules.comment.dto.CommentResponse;
import com.example.history_social_backend.modules.comment.mapper.CommentMapper;
import com.example.history_social_backend.modules.comment.repository.CommentRepository;
import com.example.history_social_backend.modules.report.dto.response.TargetPreviewResponse;
import com.example.history_social_backend.modules.user.dto.response.UserReactionResponse;
import com.example.history_social_backend.modules.user.service.UserQueryService;

@Service
@RequiredArgsConstructor
public class CommentQueryService {
    private final CommentRepository commentRepository;
    private final UserQueryService userQueryService;
    private final CommentMapper commentMapper;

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

    @Transactional(readOnly = true)
    public UUID getPostIdByCommentId(UUID commentId) {
        return commentRepository.findByIdAndStatusAndActivePost(commentId, CommentStatus.VISIBLE)
                .orElseThrow(() -> new AppException(ErrorCode.COMMENT_NOT_FOUND))
                .getPostId();
    }

    public boolean isCurrentUserAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
    }

    public boolean existsById(UUID id) {
        return commentRepository.existsByIdAndDeletedAtIsNull(id);
    }

    public UUID getAuthorIdByCommentId(UUID commentId) {
        return commentRepository.findByIdAndStatusAndActivePost(commentId, CommentStatus.VISIBLE)
                .orElseThrow(() -> new AppException(ErrorCode.COMMENT_NOT_FOUND))
                .getAuthorId();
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
}
