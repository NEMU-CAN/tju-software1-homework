package com.campus.lostfound.auth.web;

import com.campus.lostfound.auth.security.AuthGuard;
import com.campus.lostfound.auth.security.TokenService;
import com.campus.lostfound.catalog.domain.CatalogDataSource;
import com.campus.lostfound.catalog.domain.UserSeed;
import com.campus.lostfound.common.api.ApiResponse;
import com.campus.lostfound.common.exception.UnauthorizedException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

import static org.springframework.http.HttpStatus.NO_CONTENT;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final CatalogDataSource dataSource;
    private final TokenService tokenService;
    private final AuthGuard authGuard;

    public AuthController(CatalogDataSource dataSource, TokenService tokenService, AuthGuard authGuard) {
        this.dataSource = dataSource;
        this.tokenService = tokenService;
        this.authGuard = authGuard;
    }

    @PostMapping("/login")
    ApiResponse<LoginResult> login(@Valid @RequestBody LoginRequest request) {
        UserSeed user = dataSource.userByAccount(request.account())
                .filter(candidate -> tokenService.verifyPassword(request.password()))
                .orElseThrow(() -> new UnauthorizedException("账号或密码错误"));
        if (!"ACTIVE".equals(user.status())) {
            throw new UnauthorizedException("账号已停用");
        }
        String accessToken = tokenService.issueToken(user.account());
        return ApiResponse.ok(new LoginResult(
                accessToken,
                "Bearer",
                tokenService.expiresInSeconds(),
                profile(user)
        ));
    }

    @GetMapping("/me")
    ApiResponse<UserProfile> me(@RequestHeader(value = "Authorization", required = false) String authorization) {
        UserSeed user = authGuard.requireUser(authorization);
        return ApiResponse.ok(profile(user));
    }

    @PostMapping("/logout")
    @ResponseStatus(NO_CONTENT)
    void logout(@RequestHeader(value = "Authorization", required = false) String authorization) {
        authGuard.requireUser(authorization);
        tokenService.revokeHeaderToken(authorization);
    }

    @GetMapping("/demo-accounts")
    ApiResponse<Map<String, Object>> demoAccounts() {
        return ApiResponse.ok(Map.of(
                "accounts", java.util.List.of("demo_chen", "demo_zhou", "demo_lin", "demo_wu", "admin_demo"),
                "notice", "仅供本地课程演示环境登录提示"
        ));
    }

    private UserProfile profile(UserSeed user) {
        return new UserProfile(user.id(), user.account(), user.displayName(), user.role(), user.status(),
                user.avatarUrl(), user.createdAt());
    }

    record LoginRequest(
            @NotBlank(message = "账号不能为空") @Size(max = 32, message = "账号不能超过 32 个字符") String account,
            @NotBlank(message = "密码不能为空") @Size(max = 72, message = "密码不能超过 72 个字符") String password
    ) {
    }

    record LoginResult(String accessToken, String tokenType, long expiresIn, UserProfile user) {
    }

    record UserProfile(
            String id,
            String account,
            String displayName,
            String role,
            String status,
            String avatarUrl,
            String createdAt
    ) {
    }
}
