package com.campus.lostfound.notification.application;

import com.campus.lostfound.common.api.PageMeta;

import java.util.List;

public record NotificationPageView(List<NotificationView> content, int unreadCount, PageMeta page) {
}
