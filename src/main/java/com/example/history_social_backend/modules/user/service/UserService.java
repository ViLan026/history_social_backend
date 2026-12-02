package com.example.history_social_backend.modules.user.service;

import com.example.history_social_backend.common.constant.AppConstants;
import com.example.history_social_backend.core.exception.AppException;
import com.example.history_social_backend.core.exception.ErrorCode;
import com.example.history_social_backend.modules.user.domain.AccountStatus;
import com.example.history_social_backend.modules.user.domain.Profile;
import com.example.history_social_backend.modules.user.domain.Role;
import com.example.history_social_backend.modules.user.domain.User;
import com.example.history_social_backend.modules.user.dto.request.ChangePasswordRequest;
import com.example.history_social_backend.modules.user.dto.request.UserCreationRequest;
import com.example.history_social_backend.modules.user.dto.request.UserUpdateRequest;
import com.example.history_social_backend.modules.user.dto.response.UserResponse;
import com.example.history_social_backend.modules.user.dto.response.UserSummaryResponse;
import com.example.history_social_backend.modules.user.mapper.UserMapper;
import com.example.history_social_backend.modules.user.repository.ProfileRepository;
import com.example.history_social_backend.modules.user.repository.UserRepository;
import com.example.history_social_backend.modules.auth.service.AuthenticationService;
import com.example.history_social_backend.modules.moderation.domain.ModerationTargetType;
import com.example.history_social_backend.modules.moderation.service.ModerationService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.Locale;
import java.util.UUID;
import java.time.Instant;

import com.example.history_social_backend.core.security.SecurityUtils;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final ProfileRepository profileRepository;
    private final RoleService roleService;
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final UserQueryService userQueryService;
    private final ModerationService moderationService;
    private final ApplicationEventPublisher eventPublisher;
    private final AuthenticationService authenticationService;

    public record UserSuspendedEvent(UUID userId) {}

    @Transactional(readOnly = true)
    public Page<UserSummaryResponse> getAllUsers(int page, int size, String keyword) {
        Pageable pageable = PageRequest.of(page, size,
                Sort.by(Sort.Direction.DESC, "createdAt"));

        Page<User> userPage = (keyword == null || keyword.isBlank())
                ? userRepository.findAllIncludingDeleted(pageable)
                : userRepository.searchUsersIncludingDeleted(keyword.trim(), pageable);

        // Khi gọi .map(), Spring sẽ tự động lặp qua số lượng bản ghi đã lấy được
        return userPage.map(userMapper::toSummaryResponse);
    }

    public UserResponse getMe() {
        // Lấy email của user hiện tại từ SecurityContext
        String currentUserEmail = SecurityUtils.getCurrentUserEmail();

        User user = userRepository.findActiveByEmail(currentUserEmail)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));

        return userMapper.toResponse(user);
    }

    @Transactional
    public UserResponse createUser(UserCreationRequest request) {
        String email = request.getEmail().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByActiveEmail(email)) {
            throw new AppException(ErrorCode.USER_ALREADY_EXISTS);
        }

        Set<Role> roles = Set.of(roleService.findRoleByName(AppConstants.USER_ROLE));

        User user = User.builder()
                .email(email)
                .password(passwordEncoder.encode(request.getPassword().trim()))
                .status(AccountStatus.ACTIVE)
                .roles(roles)
                .build();

        String generatedUsername = generateRandomUsername(email);

        Profile profile = Profile.builder()
                .user(user)
                .username(generatedUsername)
                .displayName(generatedUsername)
                .build();
        user.setProfile(profile);

        User saved = userRepository.save(user);
        log.info("Created user with id={}", saved.getId());
        return userMapper.toResponse(saved);
    }

    private String generateRandomUsername(String email) {
        // Lấy phần tên trước ký tự '@'
        String baseName = email.substring(0, email.indexOf("@"));

        // Loại bỏ các ký tự chỉ giữ lại chữ cái và số
        baseName = baseName.replaceAll("[^a-zA-Z0-9]", "");

        if (baseName.isEmpty()) {
            baseName = "user";
        }

        String username = baseName;
        int maxTries = 3; // Giới hạn số lần thử để tránh vòng lặp vô tận
        int count = 0;

        // Kiểm tra xem username đã tồn tại trong Database chưa
        while (profileRepository.existsByUsername(username) && count < maxTries) {
            // Nếu trùng, thêm một chuỗi 5 ký tự ngẫu nhiên (từ UUID) vào đuôi
            String randomSuffix = UUID.randomUUID().toString().substring(0, 5);
            username = baseName + "_" + randomSuffix;
            count++;
        }

        // Trong trường hợp thử 5 lần vẫn trùng, dùng UUID
        if (profileRepository.existsByUsername(username)) {
            username = baseName + "_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        }

        return username;
    }

    @Transactional
    public UserResponse updateUser(UUID id, UserUpdateRequest request) {
        User user = userQueryService.findUserWithDetails(id);

        // Ensure profile exists (defensive)
        if (user.getProfile() == null) {
            Profile profile = Profile.builder().user(user).build();
            user.setProfile(profile);
        }

        userMapper.updateProfileFromRequest(user.getProfile(), request);
        return userMapper.toResponse(userRepository.save(user));
    }

    @Transactional
    public void changePassword(UUID id, ChangePasswordRequest request) {
        User user = userRepository.findActiveById(id)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));

        if (user.getStatus() != null && user.getStatus() != AccountStatus.ACTIVE) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }

        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPassword().trim())) {
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        }

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);
        log.info("Password changed for user id={}", id);
    }

    @Transactional
    public UserResponse lockUser(UUID userId, String reason) {
        User user = userRepository.lockActiveById(userId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));

        if (user.getStatus() != AccountStatus.ACTIVE) {
            throw new AppException(ErrorCode.INVALID_MODERATION_STATUS_CHANGE);
        }

        moderationService.recordStatusChange(
                ModerationTargetType.USER,
                userId,
                user.getStatus().name(),
                AccountStatus.SUSPENDED.name(),
                reason);

        user.setStatus(AccountStatus.SUSPENDED);
        eventPublisher.publishEvent(new UserSuspendedEvent(userId));

        return userMapper.toUserResponse(user);
    }

    @Transactional
    public UserResponse unlockUser(UUID userId, String reason) {
        User user = userRepository.lockActiveById(userId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));

        if (user.getStatus() != AccountStatus.SUSPENDED) {
            throw new AppException(ErrorCode.INVALID_MODERATION_STATUS_CHANGE);
        }

        moderationService.recordStatusChange(
                ModerationTargetType.USER,
                userId,
                user.getStatus().name(),
                AccountStatus.ACTIVE.name(),
                reason);

        user.setStatus(AccountStatus.ACTIVE);

        return userMapper.toUserResponse(user);
    }

    @Transactional
    public void softDeleteUser() {
        UUID userId = SecurityUtils.getCurrentUserId();
        User user = userRepository.lockByIdIncludingDeleted(userId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));

        if (user.getDeletedAt() != null) {
            throw new AppException(ErrorCode.USER_NOT_FOUND);
        }

        user.setDeletedAt(Instant.now());
        userRepository.save(user);

        authenticationService.revokeAllRefreshTokens(userId);
    }

}
