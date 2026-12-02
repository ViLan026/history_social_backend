package com.example.history_social_backend.modules.auth.service;

import com.example.history_social_backend.modules.auth.domain.RefreshToken;
import com.example.history_social_backend.modules.auth.repository.RefreshTokenRepository;

@Service
@RequiredArgsConstructor
public class RefreshTokenService {
        private final RefreshTokenRepository refreshTokenRepository;

    @Transactional
    public void revokeAllByUserId(UUID userId) {
        List<RefreshToken> tokens = refreshTokenRepository.findByUserIdAndRevokedFalse(userId);
        tokens.forEach(token -> token.setRevoked(true));
        refreshTokenRepository.saveAll(tokens);
    }
}
