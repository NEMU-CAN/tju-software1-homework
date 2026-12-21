package com.campus.lostfound.catalog.domain;

import java.util.List;
import java.util.Optional;

/**
 * 统一数据读写端口。默认基于内存 + JSON 快照实现，开箱即跑无需外部数据库配置；
 * 各业务模块（item / claim / moderation / notification / similarity）直接注入本接口即可完成读写。
 */
public interface CatalogDataSource {
    List<CategoryView> categories();

    List<ItemSeed> items();

    Optional<ItemSeed> itemById(String id);

    ItemSeed saveItem(ItemSeed item);

    List<ItemImageSeed> images();

    Optional<UserSeed> userById(String id);

    Optional<UserSeed> userByAccount(String account);

    List<ClaimSeed> claims();

    Optional<ClaimSeed> claimById(String id);

    ClaimSeed saveClaim(ClaimSeed claim);

    List<ReportSeed> reports();

    Optional<ReportSeed> reportById(String id);

    ReportSeed saveReport(ReportSeed report);

    List<NotificationSeed> notifications();

    Optional<NotificationSeed> notificationById(String id);

    NotificationSeed saveNotification(NotificationSeed notification);

    List<AuditLogSeed> auditLogs();

    AuditLogSeed appendAuditLog(AuditLogSeed auditLog);

    void reset();
}
