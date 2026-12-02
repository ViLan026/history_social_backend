package com.example.history_social_backend.modules.auth.service;

import java.text.ParseException;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.example.history_social_backend.core.exception.AppException;
import com.example.history_social_backend.core.exception.ErrorCode;
import com.example.history_social_backend.modules.auth.domain.RefreshToken;
import com.example.history_social_backend.modules.auth.dto.request.AuthenticationRequest;
import com.example.history_social_backend.modules.auth.dto.response.TokenPair;
import com.example.history_social_backend.modules.auth.repository.RefreshTokenRepository;
import com.example.history_social_backend.modules.user.domain.User;
import com.example.history_social_backend.modules.user.dto.request.UserCreationRequest;
import com.example.history_social_backend.modules.user.dto.response.UserResponse;
import com.example.history_social_backend.modules.user.service.UserService;
import com.example.history_social_backend.modules.user.repository.UserRepository;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.KeyLengthException;
import com.nimbusds.jwt.SignedJWT;

import jakarta.transaction.Transactional;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import com.example.history_social_backend.modules.user.domain.AccountStatus;

@Service
@RequiredArgsConstructor
@Slf4j
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class AuthenticationService {
    PasswordEncoder passwordEncoder;
    JwtService jwtService;
    UserService userService;
    UserRepository userRepository;
    RefreshTokenRepository refreshTokenRepository;

    @Transactional
    public UserResponse register(UserCreationRequest request) {
        // các logic nghiệp vụ riêng của luồng Đăng ký (Auth)
        // - Kiểm tra Google reCAPTCHA
        // - Ghi log hành vi đăng ký
        // - Xử lý format lại dữ liệu đầu vào trước khi lưu...

        // 2. Gọi UserService để thực hiện việc tạo và lưu User vào Database
        UserResponse newUser = userService.createUser(request);

        // các logic sau khi tạo thành công
        // - Bắn Event để gửi email kích hoạt tài khoản
        // - Khởi tạo các dữ liệu mặc định khác cho user mới...

        return newUser;
    }

    @Transactional
    public TokenPair login(AuthenticationRequest request) {
        User user = userRepository.lockActiveByEmail(request.getEmail() == null
                ? null
                : request.getEmail().trim().toLowerCase(java.util.Locale.ROOT))
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHENTICATED));

        // System.out.println("LOGIN PASSWORD = [" + request.getPassword() + "]");
        // System.out.println("LOGIN LENGTH = " + request.getPassword().length());

        if (!passwordEncoder.matches(request.getPassword(), user.getPassword()))
            throw new AppException(ErrorCode.UNAUTHENTICATED);

        if (user.getDeletedAt() != null) {
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        }

        if (user.getStatus() != AccountStatus.ACTIVE) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }

        try {
            String accessToken = jwtService.generateAccessToken(user);
            String refreshToken = jwtService.generateRefreshToken(user);

            saveRefreshToken(refreshToken, user);

            return TokenPair.builder()
                    .accessToken(accessToken)
                    .refreshToken(refreshToken)
                    // .authenticated(true)
                    .build();

        } catch (KeyLengthException | ParseException e) {
            throw new AppException(ErrorCode.TOKEN_CREATION_FAILED);
        }
    }

    private void saveRefreshToken(String token, User user) throws ParseException {
        SignedJWT jwt = SignedJWT.parse(token);

        String jti = jwt.getJWTClaimsSet().getJWTID();
        Instant expiry = jwt.getJWTClaimsSet().getExpirationTime().toInstant();

        RefreshToken entity = RefreshToken.builder()
                .id(jti)
                .userId(user.getId())
                .expiryTime(expiry)
                .revoked(false) // token chưa bị thu hồi (còn dùng được)
                .build();

        refreshTokenRepository.save(entity);
    }

    // // hàm kiểm tra token có hợp lệ, chưa bị thu hồi hay chưa hết hạn
    // public IntrospectResponse introspect(IntrospectRequest request) {
    // String token = request.getToken();

    // try {
    // jwtService.verifyAccessToken(token);
    // return IntrospectResponse.builder()
    // .valid(true)
    // .build();

    // } catch (AppException | JOSEException | ParseException e) {
    // return IntrospectResponse.builder()
    // .valid(false)
    // .build();
    // }
    // }

    @Transactional
    public TokenPair refresh(String refreshToken) {

        if (refreshToken == null || refreshToken.isBlank()) {
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        }

        try {
            SignedJWT jwt = jwtService.verifyRefreshToken(refreshToken);

            String jti = jwt.getJWTClaimsSet().getJWTID();
            String userIdClaim = jwt.getJWTClaimsSet().getStringClaim("id");
            if (userIdClaim == null || userIdClaim.isBlank()) {
                throw new AppException(ErrorCode.UNAUTHENTICATED);
            }

            java.util.UUID userId = java.util.UUID.fromString(userIdClaim);
            User user = userRepository.lockActiveById(userId)
                    .orElseThrow(() -> new AppException(ErrorCode.UNAUTHENTICATED));
            if (user.getStatus() != AccountStatus.ACTIVE) {
                throw new AppException(ErrorCode.UNAUTHENTICATED);
            }

            RefreshToken stored = refreshTokenRepository.lockById(jti)
                    .orElseThrow(() -> new AppException(
                            ErrorCode.UNAUTHENTICATED));

            if (stored.isRevoked() || !stored.getUserId().equals(userId)) {
                throw new AppException(
                        ErrorCode.UNAUTHENTICATED);
            }

            stored.setRevoked(true);
            refreshTokenRepository.save(stored);

            String newAccess = jwtService.generateAccessToken(user);

            String newRefresh = jwtService.generateRefreshToken(user);

            saveRefreshToken(newRefresh, user);

            return TokenPair.builder()
                    .accessToken(newAccess)
                    .refreshToken(newRefresh)
                    .build();

        } catch (JOSEException | ParseException | IllegalArgumentException e) {
            throw new AppException(
                    ErrorCode.UNAUTHENTICATED);
        }
    }

    public void logout(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return;
        }

        try {
            SignedJWT jwt = jwtService.verifyRefreshToken(refreshToken);

            String jti = jwt.getJWTClaimsSet().getJWTID();

            RefreshToken stored = refreshTokenRepository.findById(jti)
                    .orElse(null);

            if (stored != null && !stored.isRevoked()) {
                stored.setRevoked(true);
                refreshTokenRepository.save(stored);
            }

        } catch (AppException | JOSEException | ParseException e) {
            //
        }
    }

    @Transactional
    public void revokeAllRefreshTokens(UUID userId) {
        List<RefreshToken> tokens = refreshTokenRepository.findByUserIdAndRevokedFalse(userId);
        tokens.forEach(token -> token.setRevoked(true));
        refreshTokenRepository.saveAll(tokens);
    }

}
