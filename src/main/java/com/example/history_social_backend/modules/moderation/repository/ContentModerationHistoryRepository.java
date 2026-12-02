package com.example.history_social_backend.modules.moderation.repository;

import com.example.history_social_backend.modules.moderation.domain.ContentModerationHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface ContentModerationHistoryRepository extends JpaRepository<ContentModerationHistory, UUID> {
}