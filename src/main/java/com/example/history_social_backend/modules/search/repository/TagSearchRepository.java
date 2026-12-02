
package com.example.history_social_backend.modules.search.repository;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import com.example.history_social_backend.modules.post.domain.Tag;

public interface TagSearchRepository extends Repository<Tag, UUID> {

    interface TagSearchProjection {
        UUID getId();
        String getName();
        Long getPostCount();
    }

    @Query(value = """
        SELECT t.id AS "id",
               t.name AS "name",
               COUNT(DISTINCT p.id) AS "postCount"
        FROM tags t
        INNER JOIN post_tags pt ON pt.tag_id = t.id
        INNER JOIN posts p ON p.id = pt.post_id
        INNER JOIN users u ON u.id = p.author_id
        WHERE t.name ILIKE CONCAT('%', :keyword, '%')  ESCAPE '!'
          AND p.deleted_at IS NULL
          AND p.status = 'PUBLISHED'
          AND u.deleted_at IS NULL
          AND u.status = 'ACTIVE'
        GROUP BY t.id, t.name
        ORDER BY
            CASE
                WHEN t.name ILIKE :keyword   ESCAPE '!' THEN 0
                WHEN t.name ILIKE CONCAT(:keyword, '%')   ESCAPE '!' THEN 1
                ELSE 2
            END,
            COUNT(DISTINCT p.id) DESC,
            t.name ASC
        """,
        countQuery = """
        SELECT COUNT(*)
        FROM tags t
        WHERE t.name ILIKE CONCAT('%', :keyword, '%')  ESCAPE '!'
          AND EXISTS (
              SELECT 1
              FROM post_tags pt
              INNER JOIN posts p ON p.id = pt.post_id
              INNER JOIN users u ON u.id = p.author_id
              WHERE pt.tag_id = t.id
                AND p.deleted_at IS NULL
                AND p.status = 'PUBLISHED'
                AND u.deleted_at IS NULL
                AND u.status = 'ACTIVE'
          )
        """,
        nativeQuery = true)
    Page<TagSearchProjection> searchVisibleTags(@Param("keyword") String keyword, Pageable pageable);
}
