
package com.example.history_social_backend.modules.search.repository;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import com.example.history_social_backend.modules.post.domain.Post;

public interface PostSearchRepository extends Repository<Post, UUID> {

    interface PostSearchProjection {
        UUID getId();
        String getTitle();
        String getExcerpt();
        UUID getAuthorId();
        String getDisplayName();
        String getAvatarUrl();
        Instant getCreatedAt();
        Long getReactionCount();
        Long getCommentCount();
        Long getBookmarkCount();
    }

    @Query(
        value = """
            SELECT
                p.id AS "id",
                p.title AS "title",
                CASE
                    WHEN LENGTH(p.content) > 250 THEN LEFT(p.content, 250) || '...'
                    ELSE p.content
                END AS "excerpt",
                u.id AS "authorId",
                pr.display_name AS "displayName",
                pr.avatar_url AS "avatarUrl",
                p.created_at AS "createdAt",
                p.reaction_count AS "reactionCount",
                p.comment_count AS "commentCount",
                p.bookmark_count AS "bookmarkCount"
            FROM posts p
            INNER JOIN users u ON u.id = p.author_id
            LEFT JOIN profiles pr ON pr.user_id = u.id
            WHERE p.deleted_at IS NULL
              AND p.status = 'PUBLISHED'
              AND u.deleted_at IS NULL
              AND u.status = 'ACTIVE'
              AND (
                    p.title ILIKE CONCAT('%', :keyword, '%') ESCAPE '!'
                    OR p.content ILIKE CONCAT('%', :keyword, '%') ESCAPE '!'
              )
            ORDER BY
                CASE
                    WHEN LOWER(p.title) = LOWER(:keyword) THEN 0
                    WHEN LOWER(p.title) LIKE LOWER(CONCAT(:keyword, '%'))  ESCAPE '!'  THEN 1 
                    ELSE 2
                END,
                p.created_at DESC,
                p.id DESC
            """,
        countQuery = """
            SELECT COUNT(*)
            FROM posts p
            INNER JOIN users u ON u.id = p.author_id
            WHERE p.deleted_at IS NULL
              AND p.status = 'PUBLISHED'
              AND u.deleted_at IS NULL
              AND u.status = 'ACTIVE'
              AND (
                    p.title ILIKE CONCAT('%', :keyword, '%')  ESCAPE '!'
                    OR p.content ILIKE CONCAT('%', :keyword, '%')  ESCAPE '!'
              )
            """,
        nativeQuery = true
    )
    Page<PostSearchProjection> searchPublishedPosts(
            @Param("keyword") String keyword,
            Pageable pageable
    );
}
