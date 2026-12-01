
package com.example.history_social_backend.modules.post.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.history_social_backend.modules.post.domain.PostVersion;

public interface PostVersionRepository extends JpaRepository<PostVersion, UUID> {

    List<PostVersion> findAllByPostIdOrderByVersionNumberDesc(UUID postId);

    Optional<PostVersion> findByPostIdAndVersionNumber(UUID postId, Integer versionNumber);

    Optional<PostVersion> findTopByPostIdOrderByVersionNumberDesc(UUID postId);
}
