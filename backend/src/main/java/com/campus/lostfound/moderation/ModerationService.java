package com.campus.lostfound.moderation;

import com.campus.lostfound.catalog.application.ItemDetailView;
import com.campus.lostfound.catalog.application.ItemImageView;
import com.campus.lostfound.catalog.application.ItemSummaryView;
import com.campus.lostfound.catalog.application.UserSummary;
import com.campus.lostfound.catalog.domain.AuditLogSeed;
import com.campus.lostfound.catalog.domain.CatalogDataSource;
import com.campus.lostfound.catalog.domain.CategoryView;
import com.campus.lostfound.catalog.domain.ItemImageSeed;
import com.campus.lostfound.catalog.domain.ItemSeed;
import com.campus.lostfound.catalog.domain.NotificationSeed;
import com.campus.lostfound.catalog.domain.ReportSeed;
import com.campus.lostfound.catalog.domain.UserSeed;
import com.campus.lostfound.common.api.PageResult;
import com.campus.lostfound.common.exception.BusinessRuleException;
import com.campus.lostfound.common.exception.ResourceNotFoundException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class ModerationService {

    private static final Set<String> REPORT_REASONS = Set.of(
            "FALSE_INFO", "PRIVACY", "SPAM", "DUPLICATE", "INAPPROPRIATE", "OTHER"
    );
    private static final Set<String> RESOLUTION_ACTIONS = Set.of("NONE", "HIDE", "RESTORE", "CLOSE", "REQUEST_EDIT");
    private final CatalogDataSource dataSource;

    public ModerationService(CatalogDataSource dataSource) {
        this.dataSource = dataSource;
    }

    public PageResult<OwnedItemDetailView> reviewQueue(int page, int size) {
        validatePage(page, size);
        List<OwnedItemDetailView> queue = dataSource.items().stream()
                .filter(item -> "PENDING_REVIEW".equals(item.status()))
                .sorted(Comparator.comparing(ItemSeed::createdAt))
                .map(this::ownedDetail)
                .toList();
        return PageResult.of(queue, page, size);
    }

    public OwnedItemDetailView reviewItem(String itemId, String action, String reviewNote, int version, UserSeed admin) {
        ItemSeed item = requireItem(itemId);
        requireVersion(item, version);
        String normalizedAction = normalize(action);
        if (!"PENDING_REVIEW".equals(item.status())) {
            throw BusinessRuleException.conflict("INVALID_STATE_TRANSITION", "只有待审核记录可以执行审核");
        }
        if (!Set.of("APPROVE", "REJECT").contains(normalizedAction)) {
            throw BusinessRuleException.unprocessable("VALIDATION_ERROR", "action 仅支持 APPROVE 或 REJECT");
        }
        if ("REJECT".equals(normalizedAction)) {
            validateText(reviewNote, 1, 300, "驳回时必须填写 1–300 字审核意见");
        }

        String now = Instant.now().toString();
        String nextStatus = "APPROVE".equals(normalizedAction) ? "OPEN" : "REJECTED";
        ItemSeed updated = copyItem(item, nextStatus, item.visibilityStatus(),
                "REJECT".equals(normalizedAction) ? reviewNote.trim() : null,
                admin.id(), now, item.closedReason(), item.version() + 1, now);
        dataSource.saveItem(updated);
        saveNotification(item.ownerId(), "ITEM_REVIEWED",
                "APPROVE".equals(normalizedAction) ? "记录审核通过" : "记录需要修改",
                "APPROVE".equals(normalizedAction)
                        ? "你发布的“" + item.title() + "”已通过审核并公开展示。"
                        : "你发布的“" + item.title() + "”未通过审核：" + reviewNote.trim(),
                "ITEM", item.id(), now);
        appendAudit(admin.id(), "ITEM_REVIEW_" + normalizedAction, "ITEM", item.id(),
                "管理员完成记录审核", Map.of("from", item.status(), "to", nextStatus), now);
        return ownedDetail(updated);
    }

    public OwnedItemDetailView changeVisibility(
            String itemId, String visibilityStatus, String reason, int version, UserSeed admin
    ) {
        ItemSeed item = requireItem(itemId);
        requireVersion(item, version);
        String target = normalize(visibilityStatus);
        if (!Set.of("PUBLIC", "HIDDEN").contains(target)) {
            throw BusinessRuleException.unprocessable("VALIDATION_ERROR", "visibilityStatus 仅支持 PUBLIC 或 HIDDEN");
        }
        validateText(reason, 2, 300, "操作原因需为 2–300 字");
        if (target.equals(item.visibilityStatus())) {
            throw BusinessRuleException.conflict("VISIBILITY_UNCHANGED", "记录已经处于目标可见性状态");
        }

        String now = Instant.now().toString();
        ItemSeed updated = copyItem(item, item.status(), target, item.reviewNote(), item.reviewedBy(),
                item.reviewedAt(), item.closedReason(), item.version() + 1, now);
        dataSource.saveItem(updated);
        saveNotification(item.ownerId(), "ITEM_VISIBILITY_CHANGED", "记录可见性已变更",
                "你发布的“" + item.title() + "”已" + ("HIDDEN".equals(target) ? "被隐藏" : "恢复公开")
                        + "。原因：" + reason.trim(), "ITEM", item.id(), now);
        appendAudit(admin.id(), "ITEM_VISIBILITY_" + ("HIDDEN".equals(target) ? "HIDE" : "RESTORE"),
                "ITEM", item.id(), "管理员变更记录可见性",
                Map.of("from", item.visibilityStatus(), "to", target, "reason", reason.trim()), now);
        return ownedDetail(updated);
    }

    public ReportDetailView createReport(String itemId, String reasonCode, String description, UserSeed reporter) {
        ItemSeed item = requireItem(itemId);
        String reason = normalize(reasonCode);
        if (!REPORT_REASONS.contains(reason)) {
            throw BusinessRuleException.unprocessable("VALIDATION_ERROR", "不支持的举报原因类型");
        }
        validateText(description, 10, 500, "举报说明需为 10–500 字");
        boolean duplicate = dataSource.reports().stream().anyMatch(report ->
                report.itemId().equals(itemId)
                        && report.reporterId().equals(reporter.id())
                        && "PENDING".equals(report.status()));
        if (duplicate) {
            throw BusinessRuleException.conflict("DUPLICATE_PENDING_REPORT", "你已提交过一条待处理举报");
        }

        String now = Instant.now().toString();
        ReportSeed report = new ReportSeed(UUID.randomUUID().toString(), reporter.id(), item.id(), reason,
                description.trim(), "PENDING", null, null, null, now, null);
        dataSource.saveReport(report);
        return reportDetail(report);
    }

    public PageResult<ReportDetailView> reports(String status, int page, int size) {
        validatePage(page, size);
        String normalizedStatus = normalize(status);
        if (!normalizedStatus.isEmpty() && !Set.of("PENDING", "RESOLVED", "IGNORED").contains(normalizedStatus)) {
            throw BusinessRuleException.unprocessable("VALIDATION_ERROR", "不支持的举报状态");
        }
        List<ReportDetailView> reports = dataSource.reports().stream()
                .filter(report -> normalizedStatus.isEmpty() || normalizedStatus.equals(report.status()))
                .sorted(Comparator.comparing(ReportSeed::createdAt).reversed())
                .map(this::reportDetail)
                .toList();
        return PageResult.of(reports, page, size);
    }

    public ReportDetailView resolveReport(
            String reportId, String status, String action, String resolutionNote, UserSeed admin
    ) {
        ReportSeed report = dataSource.reportById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException("举报不存在"));
        if (!"PENDING".equals(report.status())) {
            throw BusinessRuleException.conflict("REPORT_ALREADY_RESOLVED", "该举报已经处理");
        }
        String targetStatus = normalize(status);
        String targetAction = normalize(action);
        if (!Set.of("RESOLVED", "IGNORED").contains(targetStatus) || !RESOLUTION_ACTIONS.contains(targetAction)) {
            throw BusinessRuleException.unprocessable("VALIDATION_ERROR", "举报处理状态或动作不合法");
        }
        if ("IGNORED".equals(targetStatus) && !"NONE".equals(targetAction)) {
            throw BusinessRuleException.unprocessable("VALIDATION_ERROR", "忽略举报时 action 必须为 NONE");
        }
        validateText(resolutionNote, 2, 500, "处理说明需为 2–500 字");

        ItemSeed item = requireItem(report.itemId());
        String now = Instant.now().toString();
        applyResolutionAction(item, targetAction, resolutionNote.trim(), admin, report.id(), now);
        ReportSeed updated = new ReportSeed(report.id(), report.reporterId(), report.itemId(), report.reasonCode(),
                report.description(), targetStatus, admin.id(), targetAction, resolutionNote.trim(),
                report.createdAt(), now);
        dataSource.saveReport(updated);
        saveNotification(report.reporterId(), "REPORT_RESOLVED", "举报处理完成",
                "你提交的举报已处理：" + resolutionNote.trim(), "REPORT", report.id(), now);
        if (!"NONE".equals(targetAction)) {
            saveNotification(item.ownerId(), "ITEM_MODERATION_ACTION", "记录收到治理操作",
                    "你发布的“" + item.title() + "”收到治理操作（" + targetAction + "）：" + resolutionNote.trim(),
                    "ITEM", item.id(), now);
        }
        appendAudit(admin.id(), "REPORT_" + targetStatus, "REPORT", report.id(), "管理员处理举报",
                Map.of("action", targetAction, "itemId", item.id()), now);
        return reportDetail(updated);
    }

    public PageResult<AuditLogView> auditLogs(int page, int size) {
        validatePage(page, size);
        List<AuditLogView> logs = dataSource.auditLogs().stream()
                .sorted(Comparator.comparing(AuditLogSeed::createdAt).reversed())
                .map(log -> new AuditLogView(log.id(), userSummary(log.actorId()), log.action(), log.targetType(),
                        log.targetId(), log.summary(), sanitizeMetadata(log.metadata()), log.createdAt()))
                .toList();
        return PageResult.of(logs, page, size);
    }

    private void applyResolutionAction(
            ItemSeed item, String action, String note, UserSeed admin, String reportId, String now
    ) {
        if ("NONE".equals(action)) {
            return;
        }
        String status = item.status();
        String visibility = item.visibilityStatus();
        String closedReason = item.closedReason();
        if ("HIDE".equals(action)) {
            visibility = "HIDDEN";
        } else if ("RESTORE".equals(action)) {
            visibility = "PUBLIC";
        } else if ("CLOSE".equals(action)) {
            status = "CLOSED";
            closedReason = note;
        } else if ("REQUEST_EDIT".equals(action)) {
            status = "REJECTED";
            visibility = "HIDDEN";
        }
        dataSource.saveItem(copyItem(item, status, visibility,
                "REQUEST_EDIT".equals(action) ? note : item.reviewNote(), admin.id(), now, closedReason,
                item.version() + 1, now));
        appendAudit(admin.id(), "REPORT_ACTION_" + action, "ITEM", item.id(), "举报处理联动记录状态",
                Map.of("reportId", reportId, "action", action), now);
    }

    private OwnedItemDetailView ownedDetail(ItemSeed item) {
        ItemDetailView detail = detail(item);
        long activeClaimCount = dataSource.claims().stream()
                .filter(claim -> claim.itemId().equals(item.id()))
                .filter(claim -> Set.of("PENDING", "NEED_MORE_INFO").contains(claim.status()))
                .count();
        return new OwnedItemDetailView(detail.id(), detail.itemType(), detail.category(), detail.title(),
                detail.publicDescription(), detail.occurredStartAt(), detail.occurredEndAt(), detail.locationText(),
                detail.locationCode(), detail.contactPolicy(), detail.status(), detail.visibilityStatus(), detail.owner(),
                detail.coverImageUrl(), detail.createdAt(), detail.updatedAt(), detail.version(), detail.images(),
                detail.claimable(), detail.claimDisabledReason(), item.privateHints(), item.reviewNote(),
                item.closedReason(), (int) activeClaimCount);
    }

    private ItemDetailView detail(ItemSeed item) {
        ItemSummaryView summary = summary(item);
        List<ItemImageView> images = dataSource.images().stream()
                .filter(image -> image.itemId().equals(item.id()))
                .sorted(Comparator.comparingInt(ItemImageSeed::sortOrder))
                .map(image -> new ItemImageView(image.id(), image.url(), image.thumbnailUrl()))
                .toList();
        boolean claimable = "FOUND".equals(item.itemType()) && "PUBLIC".equals(item.visibilityStatus())
                && Set.of("OPEN", "MATCHING").contains(item.status());
        return new ItemDetailView(summary.id(), summary.itemType(), summary.category(), summary.title(),
                summary.publicDescription(), summary.occurredStartAt(), summary.occurredEndAt(), summary.locationText(),
                summary.locationCode(), summary.contactPolicy(), summary.status(), summary.visibilityStatus(), summary.owner(),
                summary.coverImageUrl(), summary.createdAt(), summary.updatedAt(), summary.version(), images, claimable,
                claimable ? null : "记录当前不可认领");
    }

    private ItemSummaryView summary(ItemSeed item) {
        CategoryView category = dataSource.categories().stream()
                .filter(candidate -> candidate.id().equals(item.categoryId())).findFirst()
                .orElseThrow(() -> new IllegalStateException("记录分类不存在"));
        UserSummary owner = userSummary(item.ownerId());
        String cover = dataSource.images().stream().filter(image -> image.itemId().equals(item.id()))
                .min(Comparator.comparingInt(ItemImageSeed::sortOrder)).map(ItemImageSeed::thumbnailUrl).orElse(null);
        return new ItemSummaryView(item.id(), item.itemType(), category, item.title(), item.publicDescription(),
                item.occurredStartAt(), item.occurredEndAt(), item.locationText(), item.locationCode(), item.contactPolicy(),
                item.status(), item.visibilityStatus(), owner, cover, item.createdAt(), item.updatedAt(), item.version());
    }

    private ReportDetailView reportDetail(ReportSeed report) {
        return new ReportDetailView(report.id(), report.itemId(), userSummary(report.reporterId()), report.reasonCode(),
                report.description(), report.status(), nullableUserSummary(report.handlerId()), report.resolutionAction(),
                report.resolutionNote(), report.createdAt(), report.resolvedAt());
    }

    private UserSummary nullableUserSummary(String userId) {
        return userId == null ? null : userSummary(userId);
    }

    private UserSummary userSummary(String userId) {
        UserSeed user = dataSource.userById(userId)
                .orElseThrow(() -> new IllegalStateException("用户不存在：" + userId));
        return new UserSummary(user.id(), user.displayName(), user.avatarUrl());
    }

    private ItemSeed requireItem(String itemId) {
        return dataSource.itemById(itemId).orElseThrow(() -> new ResourceNotFoundException("记录不存在"));
    }

    private void requireVersion(ItemSeed item, int version) {
        if (item.version() != version) {
            throw BusinessRuleException.conflict("VERSION_CONFLICT", "记录已被其他操作更新，请刷新后重试");
        }
    }

    private void validatePage(int page, int size) {
        if (page < 1 || size < 1 || size > 100) {
            throw BusinessRuleException.unprocessable("VALIDATION_ERROR", "分页参数需满足 page>=1 且 1<=size<=100");
        }
    }

    private void validateText(String value, int min, int max, String message) {
        int length = value == null ? 0 : value.trim().length();
        if (length < min || length > max) {
            throw BusinessRuleException.unprocessable("VALIDATION_ERROR", message);
        }
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    private void saveNotification(
            String recipientId, String type, String title, String content, String targetType, String targetId, String now
    ) {
        dataSource.saveNotification(new NotificationSeed(UUID.randomUUID().toString(), recipientId, type, title,
                content, targetType, targetId, false, now));
    }

    private void appendAudit(
            String actorId, String action, String targetType, String targetId, String summary,
            Map<String, Object> metadata, String now
    ) {
        dataSource.appendAuditLog(new AuditLogSeed(UUID.randomUUID().toString(), actorId, action, targetType,
                targetId, summary, sanitizeMetadata(metadata), now));
    }

    private Map<String, Object> sanitizeMetadata(Map<String, Object> metadata) {
        if (metadata == null || metadata.isEmpty()) {
            return Map.of();
        }
        Map<String, Object> safe = new LinkedHashMap<>();
        metadata.forEach((key, value) -> {
            String lower = key.toLowerCase(Locale.ROOT);
            if (!lower.contains("password") && !lower.contains("token") && !lower.contains("private")
                    && !lower.contains("proof") && !lower.contains("supplement")) {
                safe.put(key, value);
            }
        });
        return Map.copyOf(safe);
    }

    private ItemSeed copyItem(
            ItemSeed item, String status, String visibility, String reviewNote, String reviewedBy,
            String reviewedAt, String closedReason, int version, String updatedAt
    ) {
        return new ItemSeed(item.id(), item.ownerId(), item.itemType(), item.categoryId(), item.title(),
                item.publicDescription(), item.privateHints(), item.occurredStartAt(), item.occurredEndAt(),
                item.locationText(), item.locationCode(), item.contactPolicy(), status, visibility, reviewNote,
                reviewedBy, reviewedAt, closedReason, version, item.createdAt(), updatedAt);
    }

    public record OwnedItemDetailView(
            String id, String itemType, CategoryView category, String title, String publicDescription,
            String occurredStartAt, String occurredEndAt, String locationText, String locationCode,
            String contactPolicy, String status, String visibilityStatus, UserSummary owner, String coverImageUrl,
            String createdAt, String updatedAt, int version, List<ItemImageView> images, boolean claimable,
            String claimDisabledReason, String privateHints, String reviewNote, String closedReason, int activeClaimCount
    ) {
    }

    public record ReportDetailView(
            String id, String itemId, UserSummary reporter, String reasonCode, String description, String status,
            UserSummary handler, String resolutionAction, String resolutionNote, String createdAt, String resolvedAt
    ) {
    }

    public record AuditLogView(
            String id, UserSummary actor, String action, String targetType, String targetId, String summary,
            Map<String, Object> metadata, String createdAt
    ) {
    }
}
