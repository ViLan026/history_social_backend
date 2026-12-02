
package com.example.history_social_backend.modules.post.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.history_social_backend.modules.follow.repository.FollowRepository;
import com.example.history_social_backend.modules.post.domain.Post;
import com.example.history_social_backend.modules.post.domain.PostStatus;
import com.example.history_social_backend.modules.post.domain.PostType;
import com.example.history_social_backend.modules.post.repository.PostRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class FeedCandidateService {

    private static final int CANDIDATES_PER_SOURCE = 300;

    private final PostRepository postRepository;
    private final FollowRepository followRepository;

    @Transactional(readOnly = true)
    public FeedCandidateResult findCandidates(UUID currentUserId) {
        PageRequest recentPage = PageRequest.of(
                0,
                CANDIDATES_PER_SOURCE,
                Sort.by(Sort.Direction.DESC, "createdAt"));

        PageRequest popularPage = PageRequest.of(
                0,
                CANDIDATES_PER_SOURCE);

        LinkedHashMap<UUID, Post> candidates = new LinkedHashMap<>();

        addCandidates(
                candidates,
                postRepository.findFeedCandidatesByStatusAndPostTypeAndDeletedAtIsNull(
                        PostStatus.PUBLISHED,
                        PostType.USER,
                        recentPage));

        addCandidates(
                candidates,
                postRepository.findPopularFeedCandidates(
                        PostStatus.PUBLISHED,
                        PostType.USER,
                        popularPage));

        List<UUID> followingIds = currentUserId == null
                ? List.of()
                : followRepository.findFollowingIdsByFollowerId(currentUserId);

        if (!followingIds.isEmpty()) {
            addCandidates(
                    candidates,
                    postRepository.findFeedCandidatesByAuthorIdInAndStatusAndPostTypeAndDeletedAtIsNull(
                            followingIds,
                            PostStatus.PUBLISHED,
                            PostType.USER,
                            recentPage));
        }

        Set<UUID> followedAuthorIds = followingIds.stream()
                .collect(Collectors.toSet());

        return new FeedCandidateResult(
                new ArrayList<>(candidates.values()),
                followedAuthorIds);
    }

    private void addCandidates(
            LinkedHashMap<UUID, Post> candidates,
            List<Post> posts) {

        for (Post post : posts) {
            candidates.putIfAbsent(post.getId(), post);
        }
    }

    public record FeedCandidateResult(
            List<Post> posts,
            Set<UUID> followedAuthorIds) {
    }
}
