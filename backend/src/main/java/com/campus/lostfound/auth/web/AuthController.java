package com.campus.lostfound.auth.web;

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

/**
 * 仅供前期联调的演示认证。安全成员接入 Spring Security/JWT 后应替换本控制器的 token 解析，
 * 但保持 OpenAPI 的请求与响应结构稳定。
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private static final String DEMO_PASSWORD = "Demo123!";
    private final CatalogDataSource dataSource;

    public AuthController(CatalogDataSource dataSource) {
        this.dataSource = dataSource;
    }

    @PostMapping("/login")
    ApiResponse<LoginResult> login(@Valid @RequestBody LoginRequest request) {
        UserSeed user = dataSource.userByAccount(request.account())
                .filter(candidate -> DEMO_PASSWORD.equals(request.password()))
                .orElseThrow(() -> new UnauthorizedException("账号或密码错误"));
        if (!"ACTIVE".equals(user.status())) {
            throw new UnauthorizedException("账号已停用");
        }
        return ApiResponse.ok(new LoginResult(
                "mock." + user.account() + ".token",
                "Bearer",
                7200,
                profile(user)
        ));
    }

    @GetMapping("/me")
    ApiResponse<UserProfile> me(@RequestHeader(value = "Authorization", required = false) String authorization) {
        String account = accountFromToken(authorization);
        UserSeed user = dataSource.userByAccount(account)
                .orElseThrow(() -> new UnauthorizedException("登录状态无效"));
        return ApiResponse.ok(profile(user));
    }

    @PostMapping("/logout")
    @ResponseStatus(NO_CONTENT)
    void logout() {
        // Mock token 无服务端状态。正式 JWT/Session 实现可在此撤销刷新令牌或会话。
    }

    @GetMapping("/demo-accounts")
    ApiResponse<Map<String, Object>> demoAccounts() {
        return ApiResponse.ok(Map.of(
                "password", DEMO_PASSWORD,
                "notice", "仅供本地课程演示，正式环境必须禁用此接口"
        ));
    }

    private String accountFromToken(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer mock.") || !authorization.endsWith(".token")) {
            throw new UnauthorizedException("请先登录");
        }
        return authorization.substring("Bearer mock.".length(), authorization.length() - ".token".length());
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
