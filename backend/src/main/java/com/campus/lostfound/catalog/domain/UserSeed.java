package com.campus.lostfound.catalog.domain;

public record UserSeed(
        String id,
        String account,
        String displayName,
        String role,
        String status,
        String avatarUrl,
        String createdAt
) {
}
