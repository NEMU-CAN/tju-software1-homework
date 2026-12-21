package com.campus.lostfound.auth.security;

import com.campus.lostfound.common.exception.UnauthorizedException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class TokenService {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String TOKEN_PREFIX = "lf.";
    private static final String MOCK_PREFIX = "mock.";
    private static final String MOCK_SUFFIX = ".token";
    private static final long EXPIRES_IN_SECONDS = 7200L;

    private final byte[] secretBytes;
    private final boolean allowMockTokens;
    private final byte[] demoPasswordSeedDigest;
    private final Set<String> revokedTokens = ConcurrentHashMap.newKeySet();

    public TokenService(
            @Value("${app.auth.secret:lost-found-course-demo-secret-2026}") String secret,
            @Value("${app.auth.allow-mock-tokens:true}") boolean allowMockTokens
    ) {
        this.secretBytes = secret.getBytes(StandardCharsets.UTF_8);
        this.allowMockTokens = allowMockTokens;
        this.demoPasswordSeedDigest = sha256("lf-demo-pwd::Demo123!");
    }

    public boolean verifyPassword(String rawPassword) {
        if (rawPassword == null) {
            return false;
        }
        return MessageDigest.isEqual(demoPasswordSeedDigest, sha256("lf-demo-pwd::" + rawPassword));
    }

    public long expiresInSeconds() {
        return EXPIRES_IN_SECONDS;
    }

    public String issueToken(String account) {
        long expiresAt = Instant.now().getEpochSecond() + EXPIRES_IN_SECONDS;
        String payload = account + ":" + expiresAt + ":" + UUID.randomUUID();
        String encodedPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        String signature = sign(encodedPayload);
        return TOKEN_PREFIX + encodedPayload + "." + signature;
    }

    public String resolveAccountFromHeader(String authorizationHeader) {
        String rawToken = extractBearerToken(authorizationHeader);
        if (revokedTokens.contains(rawToken)) {
            throw new UnauthorizedException("登录令牌已失效，请重新登录");
        }

        if (allowMockTokens && rawToken.startsWith(MOCK_PREFIX) && rawToken.endsWith(MOCK_SUFFIX)) {
            String account = rawToken.substring(MOCK_PREFIX.length(), rawToken.length() - MOCK_SUFFIX.length());
            if (account.isBlank()) {
                throw new UnauthorizedException("登录令牌无效");
            }
            return account;
        }

        if (!rawToken.startsWith(TOKEN_PREFIX)) {
            throw new UnauthorizedException("登录令牌格式无效");
        }

        String remainder = rawToken.substring(TOKEN_PREFIX.length());
        int dotIndex = remainder.indexOf('.');
        if (dotIndex <= 0 || dotIndex == remainder.length() - 1) {
            throw new UnauthorizedException("登录令牌结构无效");
        }

        String encodedPayload = remainder.substring(0, dotIndex);
        String signature = remainder.substring(dotIndex + 1);
        String expectedSignature = sign(encodedPayload);
        if (!MessageDigest.isEqual(
                expectedSignature.getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8)
        )) {
            throw new UnauthorizedException("登录令牌签名校验失败");
        }

        String payload;
        try {
            payload = new String(Base64.getUrlDecoder().decode(encodedPayload), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException exception) {
            throw new UnauthorizedException("登录令牌解码失败");
        }

        String[] parts = payload.split(":", 3);
        if (parts.length < 2 || parts[0].isBlank()) {
            throw new UnauthorizedException("登录令牌载荷无效");
        }

        long expiresAt;
        try {
            expiresAt = Long.parseLong(parts[1]);
        } catch (NumberFormatException exception) {
            throw new UnauthorizedException("登录令牌过期时间无效");
        }

        if (Instant.now().getEpochSecond() > expiresAt) {
            throw new UnauthorizedException("登录状态已过期，请重新登录");
        }

        return parts[0];
    }

    public void revokeHeaderToken(String authorizationHeader) {
        if (authorizationHeader == null || authorizationHeader.isBlank()) {
            return;
        }
        String rawToken = extractBearerToken(authorizationHeader);
        revokedTokens.add(rawToken);
    }

    private String extractBearerToken(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            throw new UnauthorizedException("请先登录");
        }
        String token = authorizationHeader.substring("Bearer ".length()).trim();
        if (token.isEmpty()) {
            throw new UnauthorizedException("请先登录");
        }
        return token;
    }

    private String sign(String data) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secretBytes, HMAC_ALGORITHM));
            byte[] digest = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("初始化令牌签名组件失败", exception);
        }
    }

    private static byte[] sha256(String input) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("初始化摘要算法失败", exception);
        }
    }
}
