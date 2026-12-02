// post/repository/PostRepository.java
package com.example.history_social_backend.modules.post.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.repository.query.Param;

import com.example.history_social_backend.modules.post.domain.Post;
import com.example.history_social_backend.modules.post.domain.PostStatus;
import com.example.history_social_backend.modules.post.domain.PostType;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PostRepository extends JpaRepository<Post, UUID> {
    @Query("SELECT p.authorId FROM Post p WHERE p.id = :postId AND p.deletedAt IS NULL")
    Optional<UUID> findAuthorIdById(@Param("postId") UUID postId);

    // Fetch Post kèm media và sources trong một query để tránh N+1.
    @Query("""
            SELECT DISTINCT p FROM Post p
            LEFT JOIN FETCH p.mediaList
            WHERE p.id = :id AND p.deletedAt IS NULL
            """)
    Optional<Post> findByIdWithDetails(@Param("id") UUID id);

    @Query("""
            SELECT DISTINCT p FROM Post p
            LEFT JOIN FETCH p.mediaList
            LEFT JOIN FETCH p.sources
            LEFT JOIN FETCH p.postTags pt
            LEFT JOIN FETCH pt.tag
            WHERE p.id = :id
            """)
    Optional<Post> findDetailsById(@Param("id") UUID id);

    @Query("""
            SELECT DISTINCT p FROM Post p
            LEFT JOIN FETCH p.mediaList
            LEFT JOIN FETCH p.sources
            LEFT JOIN FETCH p.postTags pt
            LEFT JOIN FETCH pt.tag
            WHERE p.id = :id AND p.deletedAt IS NULL
            """)
    Optional<Post> findActiveDetailsById(@Param("id") UUID id);

    @Query("""
            SELECT DISTINCT p FROM Post p
            LEFT JOIN FETCH p.mediaList
            LEFT JOIN FETCH p.sources
            LEFT JOIN FETCH p.postTags pt
            LEFT JOIN FETCH pt.tag
            WHERE p.id = :id
              AND p.postType = :postType
              AND p.deletedAt IS NULL
            """)
    Optional<Post> findActiveDetailsByIdAndPostType(
            @Param("id") UUID id,
            @Param("postType") PostType postType);

    Page<Post> findByStatusAndDeletedAtIsNull(PostStatus status, Pageable pageable);

    Page<Post> findByStatus(PostStatus status, Pageable pageable);

    Page<Post> findByStatusAndPostTypeAndDeletedAtIsNull(
            PostStatus status, PostType postType, Pageable pageable);

    Page<Post> findByAuthorIdAndStatusAndPostTypeAndDeletedAtIsNull(
            UUID authorId, PostStatus status, PostType postType, Pageable pageable);

    Page<Post> findByAuthorIdAndStatusInAndPostTypeAndDeletedAtIsNull(
            UUID authorId, Collection<PostStatus> statuses, PostType postType, Pageable pageable);

    @Query("SELECT p FROM Post p WHERE p.deletedAt IS NULL")
    Page<Post> findAllActive(Pageable pageable);

    @Query("SELECT p FROM Post p")
    Page<Post> findAllIncludingDeleted(Pageable pageable);

    // Tăng view count bằng UPDATE trực tiếp, tránh load entity.

    @Modifying
    @Query("UPDATE Post p SET p.commentCount = p.commentCount + 1 WHERE p.id = :id AND p.deletedAt IS NULL")
    int incrementCommentCount(UUID id);

    @Modifying
    @Query("UPDATE Post p SET p.commentCount = p.commentCount - 1 WHERE p.id = :id AND p.deletedAt IS NULL AND p.commentCount > 0")
    int decrementCommentCount(UUID id);

    @Modifying
    @Query("UPDATE Post p SET p.reactionCount = p.reactionCount + 1 WHERE p.id = :id AND p.deletedAt IS NULL")
    void incrementReactionCount(UUID id);

    @Modifying
    @Query("UPDATE Post p SET p.reactionCount = p.reactionCount - 1 WHERE p.id = :id AND p.deletedAt IS NULL")
    void decrementReactionCount(UUID id);

    @Modifying
    @Query("UPDATE Post p SET p.bookmarkCount = p.bookmarkCount + 1 WHERE p.id = :id AND p.deletedAt IS NULL")
    void incrementBookmarkCount(UUID id);

    @Modifying
    @Query("UPDATE Post p SET p.bookmarkCount = p.bookmarkCount - 1 WHERE p.id = :id AND p.deletedAt IS NULL AND p.bookmarkCount > 0")
    void decrementBookmarkCount(UUID id);

    @Query("SELECT p FROM Post p WHERE p.id = :id AND p.deletedAt IS NULL")
    Optional<Post> findActiveById(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Post p WHERE p.id = :id AND p.deletedAt IS NULL")
    Optional<Post> lockActiveById(@Param("id") UUID id);

    @Query(value = "SELECT * FROM posts WHERE id = :postId", nativeQuery = true)
    Optional<Post> findPostIncludingDeleted(@Param("postId") UUID postId);

    @Query(value = "SELECT EXISTS (SELECT 1 FROM posts WHERE id = :id AND deleted_at IS NULL)", nativeQuery = true)
    boolean existsActiveById(@Param("id") UUID id);

    List<Post> findFeedCandidatesByStatusAndPostTypeAndDeletedAtIsNull(PostStatus status, PostType postType,
            Pageable pageable);

    List<Post> findFeedCandidatesByAuthorIdInAndStatusAndPostTypeAndDeletedAtIsNull(
            Collection<UUID> authorIds, PostStatus status, PostType postType, Pageable pageable);

    @Query("""
            SELECT p
            FROM Post p
            WHERE p.status = :status
              AND p.postType = :postType
              AND p.deletedAt IS NULL
            ORDER BY
                (p.reactionCount
                    + 4 * p.commentCount
                    + 6 * p.bookmarkCount) DESC,
                p.createdAt DESC
            """)
    List<Post> findPopularFeedCandidates(
            @Param("status") PostStatus status,
            @Param("postType") PostType postType,
            Pageable pageable);

}
