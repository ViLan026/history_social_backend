package com.example.history_social_backend.modules.moderation.service;

import org.springframework.stereotype.Service;

import com.example.history_social_backend.core.exception.AppException;
import com.example.history_social_backend.core.exception.ErrorCode;
import com.example.history_social_backend.core.security.SecurityUtils;
import com.example.history_social_backend.modules.moderation.domain.ContentModerationHistory;
import com.example.history_social_backend.modules.moderation.domain.ModerationTargetType;
import com.example.history_social_backend.modules.moderation.repository.ContentModerationHistoryRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ModerationService {
    private final ContentModerationHistoryRepository moderationHistoryRepository;

    @Transactional
    public void recordStatusChange(ModerationTargetType targetType, UUID targetId, String oldStatus, String newStatus, String reason) {
        if (reason == null || reason.isBlank()) throw new AppException(ErrorCode.POST_MODERATION_REASON_REQUIRED);

        ContentModerationHistory history = ContentModerationHistory.builder()
                .targetType(targetType)
                .targetId(targetId)
                .oldStatus(oldStatus)
                .newStatus(newStatus)
                .changedBy(SecurityUtils.getCurrentUserId())
                .reason(reason.trim())
                .build();

        moderationHistoryRepository.save(history);
    }
}
