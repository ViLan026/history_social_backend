package com.example.history_social_backend.modules.comment.repository;

import com.example.history_social_backend.modules.comment.domain.Comment;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;
import java.time.Instant;

public interface CommentRepository extends JpaRepository<Comment, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Comment c WHERE c.id = :id AND c.deletedAt IS NULL")
    Optional<Comment> lockActiveById(@Param("id") UUID id);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "UPDATE comments SET deleted_at = CURRENT_TIMESTAMP WHERE id = :id AND deleted_at IS NULL AND is_visible = TRUE", nativeQuery = true)
    int softDeleteVisible(@Param("id") UUID id);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "UPDATE comments SET deleted_at = CURRENT_TIMESTAMP WHERE id = :id AND deleted_at IS NULL", nativeQuery = true)
    int softDelete(@Param("id") UUID id);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "UPDATE comments SET is_visible = FALSE WHERE id = :id AND deleted_at IS NULL AND is_visible = TRUE", nativeQuery = true)
    int hideVisible(@Param("id") UUID id);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "UPDATE comments SET is_visible = TRUE WHERE id = :id AND deleted_at IS NULL AND is_visible = FALSE", nativeQuery = true)
    int showHidden(@Param("id") UUID id);

    @Query("""
            SELECT c FROM Comment c
            JOIN Post p ON p.id = c.postId
            WHERE c.postId = :postId
            AND p.deletedAt IS NULL
            AND c.deletedAt IS NULL
            AND c.isVisible = true
            """)
    Page<Comment> findVisibleByPostId(@Param("postId") UUID postId, Pageable pageable);

    @Query("SELECT c FROM Comment c JOIN Post p ON p.id = c.postId WHERE c.id = :id AND c.deletedAt IS NULL AND c.isVisible = true AND p.deletedAt IS NULL")
    Optional<Comment> findVisibleByIdAndActivePost(@Param("id") UUID id);

    @Query(value = "SELECT * FROM comments WHERE id = :commentId", nativeQuery = true)
    Optional<CommentProjection> findByIdIncludingDeleted(@Param("commentId") UUID commentId);

    interface CommentProjection {
        UUID getId();

        UUID getPostId();

        UUID getAuthorId();

        String getContent();

        Instant getDeletedAt();

        Boolean getIsVisible();
    }

}
