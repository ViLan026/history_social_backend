
package com.example.history_social_backend.modules.moderation.service;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.history_social_backend.core.exception.AppException;
import com.example.history_social_backend.core.exception.ErrorCode;
import com.example.history_social_backend.core.security.SecurityUtils;
import com.example.history_social_backend.modules.moderation.domain.ModerationHistory;
import com.example.history_social_backend.modules.moderation.domain.ModerationTargetType;
import com.example.history_social_backend.modules.moderation.repository.ModerationHistoryRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ModerationService {

    private final ModerationHistoryRepository moderationHistoryRepository;

    @Transactional
    public void recordStatusChange(
            ModerationTargetType targetType,
            UUID targetId,
            String oldStatus,
            String newStatus,
            String reason) {

        if (targetType == null || targetId == null
                || oldStatus == null || oldStatus.isBlank()
                || newStatus == null || newStatus.isBlank()
                || oldStatus.equals(newStatus)) {
            throw new AppException(ErrorCode.INVALID_MODERATION_STATUS_CHANGE);
        }

        if (reason == null || reason.isBlank()) {
            throw new AppException(ErrorCode.MODERATION_REASON_REQUIRED);
        }

        UUID adminId = SecurityUtils.getCurrentUserId();

        ModerationHistory history = ModerationHistory.builder()
                .targetType(targetType)
                .targetId(targetId)
                .oldStatus(oldStatus)
                .newStatus(newStatus)
                .changedBy(adminId)
                .reason(reason.trim())
                .build();

        moderationHistoryRepository.save(history);
    }
}
