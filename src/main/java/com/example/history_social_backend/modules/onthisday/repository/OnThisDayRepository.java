
package com.example.history_social_backend.modules.onthisday.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.history_social_backend.modules.onthisday.domain.OnThisDay;
import com.example.history_social_backend.modules.post.domain.PostStatus;
import com.example.history_social_backend.modules.post.domain.PostType;

import jakarta.persistence.LockModeType;

public interface OnThisDayRepository extends JpaRepository<OnThisDay, UUID> {

    @EntityGraph(attributePaths = {
            "discussionPost",
            "discussionPost.mediaList",
            "discussionPost.sources",
            "discussionPost.postTags",
            "discussionPost.postTags.tag"
    })
    @Query("""
            SELECT DISTINCT o FROM OnThisDay o
            JOIN o.discussionPost p
            WHERE EXTRACT(MONTH FROM o.eventDate) = :month
              AND EXTRACT(DAY FROM o.eventDate) = :day
              AND p.deletedAt IS NULL
              AND p.status = :status
              AND p.postType = :postType
            ORDER BY o.eventDate ASC
            """)
    List<OnThisDay> findEventsByMonthAndDay(
            @Param("month") int month,
            @Param("day") int day,
            @Param("status") PostStatus status,
            @Param("postType") PostType postType);

    @Query("""
            SELECT o FROM OnThisDay o
            JOIN o.discussionPost p
            WHERE p.deletedAt IS NULL
              AND p.postType = :postType
            """)
    Page<OnThisDay> findAllActive(
            @Param("postType") PostType postType,
            Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT o FROM OnThisDay o
            JOIN FETCH o.discussionPost p
            WHERE o.id = :id
              AND p.deletedAt IS NULL
              AND p.postType = :postType
            """)
    Optional<OnThisDay> lockActiveById(
            @Param("id") UUID id,
            @Param("postType") PostType postType);
}
