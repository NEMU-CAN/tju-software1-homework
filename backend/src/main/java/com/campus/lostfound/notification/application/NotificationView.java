package com.campus.lostfound.notification.application;

public record NotificationView(
        String id,
        String type,
        String title,
        String content,
        String targetType,
        String targetId,
        boolean isRead,
        String createdAt
) {
}
