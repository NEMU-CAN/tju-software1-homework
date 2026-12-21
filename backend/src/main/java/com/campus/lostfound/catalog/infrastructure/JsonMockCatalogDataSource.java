package com.campus.lostfound.catalog.infrastructure;

import com.campus.lostfound.catalog.domain.AuditLogSeed;
import com.campus.lostfound.catalog.domain.CatalogDataSource;
import com.campus.lostfound.catalog.domain.CategoryView;
import com.campus.lostfound.catalog.domain.ClaimSeed;
import com.campus.lostfound.catalog.domain.ItemImageSeed;
import com.campus.lostfound.catalog.domain.ItemSeed;
import com.campus.lostfound.catalog.domain.MockDatabase;
import com.campus.lostfound.catalog.domain.NotificationSeed;
import com.campus.lostfound.catalog.domain.ReportSeed;
import com.campus.lostfound.catalog.domain.UserSeed;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

@Component
public class JsonMockCatalogDataSource implements CatalogDataSource {

    private static final Logger log = LoggerFactory.getLogger(JsonMockCatalogDataSource.class);

    private final ObjectMapper objectMapper;
    private final MockDatabase seedDatabase;
    private final Path runtimeSnapshotPath;

    private List<UserSeed> users;
    private List<CategoryView> categories;
    private List<ItemSeed> items;
    private List<ItemImageSeed> itemImages;
    private List<ClaimSeed> claims;
    private List<ReportSeed> reports;
    private List<NotificationSeed> notifications;
    private List<AuditLogSeed> auditLogs;

    public JsonMockCatalogDataSource(
            ObjectMapper objectMapper,
            @Value("${app.mock-data-path:../mock/db.json}") String mockDataPath,
            @Value("${app.runtime-data-path:}") String runtimeDataPath
    ) {
        this.objectMapper = objectMapper;
        this.runtimeSnapshotPath = runtimeDataPath == null || runtimeDataPath.isBlank()
                ? null
                : Path.of(runtimeDataPath).toAbsolutePath().normalize();

        Path seedPath = Path.of(mockDataPath).toAbsolutePath().normalize();
        if (!Files.isRegularFile(seedPath)) {
            throw new IllegalStateException("Mock 数据文件不存在：" + seedPath);
        }
        try {
            this.seedDatabase = objectMapper.readValue(seedPath.toFile(), MockDatabase.class);
            MockDatabase initial = (this.runtimeSnapshotPath != null && Files.isRegularFile(this.runtimeSnapshotPath))
                    ? objectMapper.readValue(this.runtimeSnapshotPath.toFile(), MockDatabase.class)
                    : this.seedDatabase;
            loadFrom(initial);
            log.info("已载入数据源：{} 个用户、{} 个分类、{} 条记录、{} 条认领",
                    users.size(), categories.size(), items.size(), claims.size());
        } catch (RuntimeException exception) {
            throw new IllegalStateException("无法读取数据文件：" + seedPath, exception);
        }
    }

    private synchronized void loadFrom(MockDatabase db) {
        this.users = new ArrayList<>(db.users());
        this.categories = new ArrayList<>(db.categories());
        this.items = new ArrayList<>(db.items());
        this.itemImages = new ArrayList<>(db.itemImages());
        this.claims = new ArrayList<>(db.claims());
        this.reports = new ArrayList<>(db.reports());
        this.notifications = new ArrayList<>(db.notifications());
        this.auditLogs = new ArrayList<>(db.auditLogs());
    }

    @Override
    public synchronized void reset() {
        loadFrom(this.seedDatabase);
        flushSnapshot();
    }

    @Override
    public synchronized List<CategoryView> categories() {
        return List.copyOf(categories);
    }

    @Override
    public synchronized List<ItemSeed> items() {
        return List.copyOf(items);
    }

    @Override
    public synchronized Optional<ItemSeed> itemById(String id) {
        return items.stream().filter(item -> item.id().equals(id)).findFirst();
    }

    @Override
    public synchronized ItemSeed saveItem(ItemSeed item) {
        upsert(items, item, ItemSeed::id);
        flushSnapshot();
        return item;
    }

    @Override
    public synchronized List<ItemImageSeed> images() {
        return List.copyOf(itemImages);
    }

    @Override
    public synchronized Optional<UserSeed> userById(String id) {
        return users.stream().filter(user -> user.id().equals(id)).findFirst();
    }

    @Override
    public synchronized Optional<UserSeed> userByAccount(String account) {
        return users.stream().filter(user -> user.account().equalsIgnoreCase(account)).findFirst();
    }

    @Override
    public synchronized List<ClaimSeed> claims() {
        return List.copyOf(claims);
    }

    @Override
    public synchronized Optional<ClaimSeed> claimById(String id) {
        return claims.stream().filter(claim -> claim.id().equals(id)).findFirst();
    }

    @Override
    public synchronized ClaimSeed saveClaim(ClaimSeed claim) {
        upsert(claims, claim, ClaimSeed::id);
        flushSnapshot();
        return claim;
    }

    @Override
    public synchronized List<ReportSeed> reports() {
        return List.copyOf(reports);
    }

    @Override
    public synchronized Optional<ReportSeed> reportById(String id) {
        return reports.stream().filter(report -> report.id().equals(id)).findFirst();
    }

    @Override
    public synchronized ReportSeed saveReport(ReportSeed report) {
        upsert(reports, report, ReportSeed::id);
        flushSnapshot();
        return report;
    }

    @Override
    public synchronized List<NotificationSeed> notifications() {
        return List.copyOf(notifications);
    }

    @Override
    public synchronized Optional<NotificationSeed> notificationById(String id) {
        return notifications.stream().filter(notification -> notification.id().equals(id)).findFirst();
    }

    @Override
    public synchronized NotificationSeed saveNotification(NotificationSeed notification) {
        upsert(notifications, notification, NotificationSeed::id);
        flushSnapshot();
        return notification;
    }

    @Override
    public synchronized List<AuditLogSeed> auditLogs() {
        return List.copyOf(auditLogs);
    }

    @Override
    public synchronized AuditLogSeed appendAuditLog(AuditLogSeed auditLog) {
        auditLogs.add(auditLog);
        flushSnapshot();
        return auditLog;
    }

    private <T> void upsert(List<T> target, T entity, Function<T, String> idExtractor) {
        String id = idExtractor.apply(entity);
        for (int index = 0; index < target.size(); index++) {
            if (idExtractor.apply(target.get(index)).equals(id)) {
                target.set(index, entity);
                return;
            }
        }
        target.add(entity);
    }

    private void flushSnapshot() {
        if (runtimeSnapshotPath == null) {
            return;
        }
        try {
            if (runtimeSnapshotPath.getParent() != null) {
                Files.createDirectories(runtimeSnapshotPath.getParent());
            }
            MockDatabase snapshot = new MockDatabase(
                    seedDatabase.meta(),
                    users,
                    categories,
                    items,
                    itemImages,
                    claims,
                    reports,
                    notifications,
                    seedDatabase.similarityResults(),
                    auditLogs
            );
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(runtimeSnapshotPath.toFile(), snapshot);
        } catch (IOException | RuntimeException exception) {
            log.warn("写入运行时数据快照失败：{}", runtimeSnapshotPath, exception);
        }
    }
}
