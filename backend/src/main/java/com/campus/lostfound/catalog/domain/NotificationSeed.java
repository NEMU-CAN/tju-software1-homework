package com.campus.lostfound.catalog.domain;

public record NotificationSeed(
        String id,
        String recipientId,
        String type,
        String title,
        String content,
        String targetType,
        String targetId,
        boolean isRead,
        String createdAt
) {
}
