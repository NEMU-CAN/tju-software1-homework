package com.campus.lostfound.catalog.domain;

import java.util.List;
import java.util.Map;

public record MockDatabase(
        Map<String, Object> meta,
        List<UserSeed> users,
        List<CategoryView> categories,
        List<ItemSeed> items,
        List<ItemImageSeed> itemImages,
        List<ClaimSeed> claims,
        List<ReportSeed> reports,
        List<NotificationSeed> notifications,
        List<Map<String, Object>> similarityResults,
        List<AuditLogSeed> auditLogs
) {
    public MockDatabase {
        meta = meta == null ? Map.of() : Map.copyOf(meta);
        users = users == null ? List.of() : List.copyOf(users);
        categories = categories == null ? List.of() : List.copyOf(categories);
        items = items == null ? List.of() : List.copyOf(items);
        itemImages = itemImages == null ? List.of() : List.copyOf(itemImages);
        claims = claims == null ? List.of() : List.copyOf(claims);
        reports = reports == null ? List.of() : List.copyOf(reports);
        notifications = notifications == null ? List.of() : List.copyOf(notifications);
        similarityResults = similarityResults == null ? List.of() : List.copyOf(similarityResults);
        auditLogs = auditLogs == null ? List.of() : List.copyOf(auditLogs);
    }
}
