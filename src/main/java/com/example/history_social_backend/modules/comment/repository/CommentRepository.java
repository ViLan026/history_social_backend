package com.example.history_social_backend.modules.comment.repository;

import com.example.history_social_backend.modules.comment.domain.Comment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface CommentRepository extends JpaRepository<Comment, UUID> {

    @Query("""
            SELECT c FROM Comment c
            WHERE c.postId = :postId
            AND c.deletedAt IS NULL
            AND c.isVisible = true
            """)
    Page<Comment> findVisibleByPostId(@Param("postId") UUID postId, Pageable pageable);

    @Query(value = "SELECT * FROM comments WHERE id = :commentId", nativeQuery = true)
    Optional<CommentProjection> findByIdIncludingDeleted(@Param("commentId") UUID commentId);

    interface CommentProjection {
        UUID getId();
        UUID getPostId();
        UUID getAuthorId();
        String getContent();
        java.time.LocalDateTime getDeletedAt();
    }
}
