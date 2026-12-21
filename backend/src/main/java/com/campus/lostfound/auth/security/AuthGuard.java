package com.campus.lostfound.auth.security;

import com.campus.lostfound.catalog.domain.CatalogDataSource;
import com.campus.lostfound.catalog.domain.UserSeed;
import com.campus.lostfound.common.exception.ForbiddenException;
import com.campus.lostfound.common.exception.UnauthorizedException;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * 统一身份认证与权限守卫，供 item / claim / moderation / notification 等模块控制器直接调用。
 */
@Component
public class AuthGuard {

    private final TokenService tokenService;
    private final CatalogDataSource dataSource;

    public AuthGuard(TokenService tokenService, CatalogDataSource dataSource) {
        this.tokenService = tokenService;
        this.dataSource = dataSource;
    }

    public UserSeed requireUser(String authorizationHeader) {
        String account = tokenService.resolveAccountFromHeader(authorizationHeader);
        UserSeed user = dataSource.userByAccount(account)
                .orElseThrow(() -> new UnauthorizedException("登录状态无效"));
        if (!"ACTIVE".equals(user.status())) {
            throw new UnauthorizedException("账号已停用");
        }
        return user;
    }

    public Optional<UserSeed> optionalUser(String authorizationHeader) {
        if (authorizationHeader == null || authorizationHeader.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(requireUser(authorizationHeader));
    }

    public UserSeed requireAdmin(String authorizationHeader) {
        UserSeed user = requireUser(authorizationHeader);
        if (!"ADMIN".equals(user.role())) {
            throw new ForbiddenException("仅管理员可执行此操作");
        }
        return user;
    }

    public void requireOwnerOrAdmin(UserSeed actor, String resourceOwnerId) {
        if (actor == null) {
            throw new UnauthorizedException("请先登录");
        }
        if (!"ADMIN".equals(actor.role()) && !actor.id().equals(resourceOwnerId)) {
            throw new ForbiddenException("无权操作他人的资源");
        }
    }
}
