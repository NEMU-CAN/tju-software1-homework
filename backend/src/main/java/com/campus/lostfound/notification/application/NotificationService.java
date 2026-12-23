package com.campus.lostfound.notification.application;

import com.campus.lostfound.auth.security.AuthGuard;
import com.campus.lostfound.catalog.domain.CatalogDataSource;
import com.campus.lostfound.catalog.domain.NotificationSeed;
import com.campus.lostfound.catalog.domain.UserSeed;
import com.campus.lostfound.common.api.PageResult;
import com.campus.lostfound.common.exception.BusinessRuleException;
import com.campus.lostfound.common.exception.ResourceNotFoundException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * 站内通知的查询、未读统计与写入。通知只对接收人本人可见。
 */
@Service
public class NotificationService {

    private final CatalogDataSource dataSource;
    private final AuthGuard authGuard;
    private final Object writeLock = new Object();

    public NotificationService(CatalogDataSource dataSource, AuthGuard authGuard) {
        this.dataSource = dataSource;
        this.authGuard = authGuard;
    }

    public NotificationPageView listMine(String authorizationHeader, boolean unreadOnly, int page, int size) {
        UserSeed actor = authGuard.requireUser(authorizationHeader);
        if (page < 1 || size < 1 || size > 100) {
            throw BusinessRuleException.unprocessable("VALIDATION_ERROR", "分页参数需满足 page>=1 且 1<=size<=100");
        }

        List<NotificationSeed> mine = dataSource.notifications().stream()
                .filter(notification -> notification.recipientId().equals(actor.id()))
                .sorted(Comparator.comparing(NotificationSeed::createdAt).reversed())
                .toList();
        int unreadCount = (int) mine.stream().filter(notification -> !notification.isRead()).count();
        List<NotificationView> views = mine.stream()
                .filter(notification -> !unreadOnly || !notification.isRead())
                .map(this::view)
                .toList();
        PageResult<NotificationView> paged = PageResult.of(views, page, size);
        return new NotificationPageView(paged.content(), unreadCount, paged.page());
    }

    public void markRead(String authorizationHeader, String notificationId) {
        UserSeed actor = authGuard.requireUser(authorizationHeader);
        synchronized (writeLock) {
            NotificationSeed notification = dataSource.notificationById(notificationId)
                    .filter(candidate -> candidate.recipientId().equals(actor.id()))
                    .orElseThrow(() -> new ResourceNotFoundException("通知不存在"));
            if (notification.isRead()) {
                return;
            }
            dataSource.saveNotification(new NotificationSeed(
                    notification.id(), notification.recipientId(), notification.type(),
                    notification.title(), notification.content(), notification.targetType(),
                    notification.targetId(), true, notification.createdAt()
            ));
        }
    }

    /**
     * 供认领、审核等业务模块写入通知。调用方需保证 content 不包含私密证明原文。
     */
    public NotificationSeed send(
            String recipientId,
            String type,
            String title,
            String content,
            String targetType,
            String targetId
    ) {
        NotificationSeed notification = new NotificationSeed(
                UUID.randomUUID().toString(),
                recipientId,
                type,
                title,
                content,
                targetType,
                targetId,
                false,
                Instant.now().truncatedTo(ChronoUnit.SECONDS).toString()
        );
        synchronized (writeLock) {
            return dataSource.saveNotification(notification);
        }
    }

    private NotificationView view(NotificationSeed notification) {
        return new NotificationView(
                notification.id(), notification.type(), notification.title(), notification.content(),
                notification.targetType(), notification.targetId(), notification.isRead(), notification.createdAt()
        );
    }
}
