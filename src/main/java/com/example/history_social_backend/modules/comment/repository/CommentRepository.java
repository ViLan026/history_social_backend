
package com.example.history_social_backend.modules.comment.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.history_social_backend.modules.comment.domain.Comment;
import com.example.history_social_backend.modules.comment.domain.CommentStatus;

import jakarta.persistence.LockModeType;

public interface CommentRepository extends JpaRepository<Comment, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Comment c WHERE c.id = :id AND c.deletedAt IS NULL")
    Optional<Comment> lockActiveById(@Param("id") UUID id);

    @Query("""
            SELECT c FROM Comment c
            JOIN Post p ON p.id = c.postId
            WHERE c.postId = :postId
            AND p.deletedAt IS NULL
            AND c.deletedAt IS NULL
            AND c.status = :status
            """)
    Page<Comment> findByPostIdAndStatus(@Param("postId") UUID postId, @Param("status") CommentStatus status, Pageable pageable);

    @Query("""
            SELECT c FROM Comment c
            JOIN Post p ON p.id = c.postId
            WHERE c.id = :id
            AND c.deletedAt IS NULL
            AND c.status = :status
            AND p.deletedAt IS NULL
            """)
    Optional<Comment> findByIdAndStatusAndActivePost(@Param("id") UUID id, @Param("status") CommentStatus status);

    @Query(value = "SELECT id, post_id AS \"postId\", author_id AS \"authorId\", content, deleted_at AS \"deletedAt\", status FROM comments WHERE id = :commentId", nativeQuery = true)
    Optional<CommentProjection> findByIdIncludingDeleted(@Param("commentId") UUID commentId);

    interface CommentProjection {
        UUID getId();
        UUID getPostId();
        UUID getAuthorId();
        String getContent();
        Instant getDeletedAt();
        String getStatus();
    }

    boolean existsByIdAndDeletedAtIsNull(UUID id);

    
}
