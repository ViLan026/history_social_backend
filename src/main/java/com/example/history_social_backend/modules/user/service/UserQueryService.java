package com.example.history_social_backend.modules.user.service;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.history_social_backend.core.exception.AppException;
import com.example.history_social_backend.core.exception.ErrorCode;
import com.example.history_social_backend.modules.user.domain.Profile;
import com.example.history_social_backend.modules.user.domain.User;
import com.example.history_social_backend.modules.user.dto.response.ProfileResponse;
import com.example.history_social_backend.modules.user.dto.response.UserReactionResponse;
import com.example.history_social_backend.modules.user.dto.response.UserResponse;
import com.example.history_social_backend.modules.user.mapper.UserMapper;
import com.example.history_social_backend.modules.user.repository.ProfileRepository;
import com.example.history_social_backend.modules.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class UserQueryService {

    private final UserRepository userRepository;
    private final ProfileRepository profileRepository;
    private final UserMapper userMapper;

    @Transactional(readOnly = true)
    public UserResponse getUserById(UUID id) {
        User user = findUserWithDetails(id);
        return userMapper.toResponse(user);
    }

    public Profile getProfileByUserId(UUID userId) {
        validateUserExists(userId);
        return profileRepository.findById(userId)
                .orElseThrow(() -> new AppException(ErrorCode.PROFILE_NOT_FOUND));
    }

    public void validateUserExists(UUID userId) {

        if (userRepository.findActiveById(userId).isEmpty()) {

            throw new AppException(ErrorCode.USER_NOT_FOUND);
        }
    }

    public Map<UUID, Profile> getProfilesByUserIds(List<UUID> userIds) {
        return userRepository.findUsersWithProfileByIds(Set.copyOf(userIds)).stream()
                .filter(user -> user.getProfile() != null)
                .collect(Collectors.toMap(User::getId, User::getProfile));
    }

    @Transactional(readOnly = true)
    public String getUserName(UUID id) {
        return userRepository.findUsernameByUserId(id);
    }

    protected User findUserWithDetails(UUID id) {
        return userRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));
    }

    public User findByEmail(String email) {
        return userRepository.findActiveByEmail(email == null ? null : email.trim().toLowerCase(Locale.ROOT))
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHENTICATED));
    }

    public User findById(UUID id) {
        return userRepository.findActiveById(id)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));
    }

    public UUID getUserIdByEmail(String email) {
        return userRepository.findActiveByEmail(email)
                .map(User::getId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));
    }

    @Transactional(readOnly = true)
    public String getUserNameIncludingDeleted(UUID id) {
        return userRepository.findUsernameByUserIdIncludingDeleted(id);
    }

    // Trả về Map để Module Reaction dễ dàng lấy thông tin theo UUID
    public Map<UUID, UserReactionResponse> getUserReactionInfoMap(Set<UUID> userIds) {
        List<User> users = userRepository.findUsersWithProfileByIds(userIds);

        return users.stream().collect(Collectors.toMap(
                User::getId,
                user -> UserReactionResponse.builder()
                        .userId(user.getId())
                        .displayName(user.getProfile() != null ? user.getProfile().getDisplayName() : "Unknown")
                        .avatarUrl(user.getProfile() != null ? user.getProfile().getAvatarUrl() : null)
                        .build()));
    }
    
    public Map<UUID, ProfileResponse> getUsergetUserFollowInfoMap(Set<UUID> userIds) {
        List<User> users = userRepository.findUsersWithProfileByIds(userIds);

        return users.stream().collect(Collectors.toMap(
                User::getId,
                user -> ProfileResponse.builder()
                        .userId(user.getId())
                        .username(user.getProfile().getUsername() != null ? user.getProfile().getUsername() : "Unknown")
                        .displayName(user.getProfile() != null ? user.getProfile().getDisplayName() : "Unknown")
                        .avatarUrl(user.getProfile() != null ? user.getProfile().getAvatarUrl() : null)
                        .build()));
    }

    public UserReactionResponse getUserInfo(UUID id) {
        User user = findById(id);
        return UserReactionResponse.builder()
                .userId(user.getId())
                .displayName(user.getProfile() != null ? user.getProfile().getDisplayName() : "Unknown")
                .avatarUrl(user.getProfile() != null ? user.getProfile().getAvatarUrl() : null)
                .build();
    }

}
