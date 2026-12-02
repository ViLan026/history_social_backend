
package com.example.history_social_backend.modules.post.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.example.history_social_backend.modules.post.domain.Post;

@Service
public class FeedRankingService {

    public static final double POPULARITY_WEIGHT = 0.4;
    public static final double RECENCY_WEIGHT = 0.3;
    public static final double AFFINITY_WEIGHT = 0.3;

    public static final double REACTION_WEIGHT = 1.0;
    public static final double COMMENT_WEIGHT = 4.0;
    public static final double BOOKMARK_WEIGHT = 6.0;

    private static final double POPULARITY_SCALE = 100.0;
    private static final double RECENCY_DECAY_HOURS = 24.0;

    public double calculatePopularity(Post post) {
        long reactions = post.getReactionCount() != null
                ? post.getReactionCount() : 0L;
        long comments = post.getCommentCount() != null
                ? post.getCommentCount() : 0L;
        long bookmarks = post.getBookmarkCount() != null
                ? post.getBookmarkCount() : 0L;

        double rawScore = reactions * REACTION_WEIGHT
                + comments * COMMENT_WEIGHT
                + bookmarks * BOOKMARK_WEIGHT;

        return rawScore / (rawScore + POPULARITY_SCALE);
    }

    public double calculateRecency(Post post, Instant now) {
        Instant createdAt = post.getCreatedAt();

        if (createdAt == null) {
            return 0.0;
        }

        double ageHours = Math.max(
                0.0,
                Duration.between(createdAt, now).toMillis() / 3_600_000.0);

        return 1.0 / (ageHours / RECENCY_DECAY_HOURS + 1.0);
    }

    public double calculateAffinity(
            Post post,
            Set<UUID> followedAuthorIds) {

        if (followedAuthorIds == null || followedAuthorIds.isEmpty()) {
            return 0.0;
        }

        return followedAuthorIds.contains(post.getAuthorId())
                ? 1.0
                : 0.0;
    }

    public double calculateFeedScore(
            Post post,
            Set<UUID> followedAuthorIds,
            Instant now) {

        double popularity = calculatePopularity(post);
        double recency = calculateRecency(post, now);
        double affinity = calculateAffinity(post, followedAuthorIds);

        return popularity * POPULARITY_WEIGHT
                + recency * RECENCY_WEIGHT
                + affinity * AFFINITY_WEIGHT;
    }
}
