
package com.example.history_social_backend.modules.search.repository;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import com.example.history_social_backend.modules.user.domain.User;

public interface UserSearchRepository extends Repository<User, UUID> {

    interface UserSearchProjection {
        UUID getUserId();
        String getUsername();
        String getDisplayName();
        String getAvatarUrl();
        Long getFollowerCount();
    }

    @Query(
        value = """
            SELECT
                pr.user_id AS "userId",
                pr.username AS "username",
                COALESCE(NULLIF(BTRIM(pr.display_name), ''), pr.username) AS "displayName",
                pr.avatar_url AS "avatarUrl",
                pr.follower_count AS "followerCount"
            FROM profiles pr
            INNER JOIN users u ON u.id = pr.user_id
            WHERE u.deleted_at IS NULL
              AND u.status = 'ACTIVE'
              AND (
                    pr.username ILIKE CONCAT('%', :keyword, '%') ESCAPE '!'
                    OR COALESCE(pr.display_name, '') ILIKE CONCAT('%', :keyword, '%') ESCAPE '!'
              )
            ORDER BY
                CASE
                    WHEN pr.username ILIKE :keyword ESCAPE '!' THEN 0
                    WHEN pr.username ILIKE CONCAT(:keyword, '%') ESCAPE '!' THEN 1
                    WHEN pr.display_name ILIKE :keyword ESCAPE '!' THEN 2
                    WHEN pr.display_name ILIKE CONCAT(:keyword, '%') ESCAPE '!' THEN 3
                    ELSE 4
                END,
                pr.follower_count DESC,
                pr.username ASC
            """,
        countQuery = """
            SELECT COUNT(*)
            FROM profiles pr
            INNER JOIN users u ON u.id = pr.user_id
            WHERE u.deleted_at IS NULL
              AND u.status = 'ACTIVE'
              AND (
                    pr.username ILIKE CONCAT('%', :keyword, '%') ESCAPE '!'
                    OR COALESCE(pr.display_name, '') ILIKE CONCAT('%', :keyword, '%') ESCAPE '!'
              )
            """,
        nativeQuery = true
    )
    Page<UserSearchProjection> searchActiveUsers(
            @Param("keyword") String keyword,
            Pageable pageable
    );
}
