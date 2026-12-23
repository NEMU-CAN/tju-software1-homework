package com.campus.lostfound.claim.application;

import com.campus.lostfound.auth.security.AuthGuard;
import com.campus.lostfound.catalog.application.ItemCatalogService;
import com.campus.lostfound.catalog.application.ItemSummaryView;
import com.campus.lostfound.catalog.application.UserSummary;
import com.campus.lostfound.catalog.domain.AuditLogSeed;
import com.campus.lostfound.catalog.domain.CatalogDataSource;
import com.campus.lostfound.catalog.domain.ClaimSeed;
import com.campus.lostfound.catalog.domain.ItemSeed;
import com.campus.lostfound.catalog.domain.UserSeed;
import com.campus.lostfound.claim.domain.ClaimAction;
import com.campus.lostfound.claim.domain.ClaimStatus;
import com.campus.lostfound.common.api.PageResult;
import com.campus.lostfound.common.exception.BusinessRuleException;
import com.campus.lostfound.common.exception.ForbiddenException;
import com.campus.lostfound.common.exception.ResourceNotFoundException;
import com.campus.lostfound.notification.application.NotificationService;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 认领申请的状态机与事务联动。
 *
 * <p>内存 Mock 数据源没有数据库事务，这里用服务层临界区（stateLock）把“申请状态 + 记录状态 +
 * 其余活跃申请 + 通知/审计”包裹成原子操作；接入数据库后由事务与行锁/版本号保证同样语义。</p>
 */
@Service
public class ClaimService {

    private static final String FOUND = "FOUND";
    private static final String PUBLIC = "PUBLIC";
    private static final String OPEN = "OPEN";
    private static final String MATCHING = "MATCHING";
    private static final String RETURNED = "RETURNED";

    private final CatalogDataSource dataSource;
    private final AuthGuard authGuard;
    private final ItemCatalogService catalogService;
    private final NotificationService notificationService;
    private final Object stateLock = new Object();

    public ClaimService(
            CatalogDataSource dataSource,
            AuthGuard authGuard,
            ItemCatalogService catalogService,
            NotificationService notificationService
    ) {
        this.dataSource = dataSource;
        this.authGuard = authGuard;
        this.catalogService = catalogService;
        this.notificationService = notificationService;
    }

    /**
     * 对公开拾获记录提交认领申请。首个有效申请会把记录从 OPEN 推进为 MATCHING，并通知发布者。
     */
    public ClaimDetailView createClaim(String authorizationHeader, String itemId, CreateClaimRequest request) {
        UserSeed actor = authGuard.requireUser(authorizationHeader);
        String proofNote = requiredText(request == null ? null : request.proofNote(), "proofNote", 20, 800);
        synchronized (stateLock) {
            ItemSeed item = dataSource.itemById(itemId)
                    .orElseThrow(() -> new ResourceNotFoundException("记录不存在或当前不可见"));
            ensureVisibleTo(item, actor);
            if (item.ownerId().equals(actor.id())) {
                throw BusinessRuleException.conflict("CANNOT_CLAIM_OWN_ITEM", "不能认领自己发布的记录");
            }
            if (!FOUND.equals(item.itemType()) || !PUBLIC.equals(item.visibilityStatus())
                    || !isClaimableStatus(item.status())) {
                throw BusinessRuleException.conflict("ITEM_NOT_CLAIMABLE", "只有公开且处于可认领状态的拾获记录可以提交认领申请");
            }
            boolean duplicate = dataSource.claims().stream()
                    .anyMatch(claim -> claim.itemId().equals(itemId)
                            && claim.applicantId().equals(actor.id())
                            && isActive(claim.status()));
            if (duplicate) {
                throw BusinessRuleException.conflict("DUPLICATE_ACTIVE_CLAIM", "你对这条记录已有处理中的认领申请");
            }

            String now = now();
            ClaimSeed created = dataSource.saveClaim(new ClaimSeed(
                    UUID.randomUUID().toString(), itemId, actor.id(), proofNote, null,
                    ClaimStatus.PENDING.name(), null, null, null, 0, now, now
            ));
            if (OPEN.equals(item.status())) {
                dataSource.saveItem(withItemStatus(item, MATCHING, now));
            }
            notificationService.send(
                    item.ownerId(), "CLAIM_SUBMITTED", "收到新的认领申请",
                    "你发布的“" + item.title() + "”收到一条新的认领申请。",
                    "CLAIM", created.id()
            );
            return toView(created);
        }
    }

    /**
     * 查询“我提交的申请”（默认）或“我收到的申请”（scope=received，即本人发布记录收到的申请）。
     * 两个视图都只返回当前登录用户有权查看的申请。
     */
    public PageResult<ClaimDetailView> listMyClaims(
            String authorizationHeader,
            String status,
            String scope,
            int page,
            int size
    ) {
        UserSeed actor = authGuard.requireUser(authorizationHeader);
        validatePage(page, size);
        ClaimStatus statusFilter = null;
        if (status != null && !status.isBlank()) {
            statusFilter = ClaimStatus.parse(status);
            if (statusFilter == null) {
                throw BusinessRuleException.unprocessable("VALIDATION_ERROR", "status 取值不合法");
            }
        }
        String currentScope = scope == null || scope.isBlank() ? "submitted" : scope.trim().toLowerCase(Locale.ROOT);
        if (!"submitted".equals(currentScope) && !"received".equals(currentScope)) {
            throw BusinessRuleException.unprocessable("VALIDATION_ERROR", "scope 仅支持 submitted 或 received");
        }

        final ClaimStatus filter = statusFilter;
        List<ClaimSeed> selected;
        if ("received".equals(currentScope)) {
            Set<String> ownedItemIds = dataSource.items().stream()
                    .filter(item -> item.ownerId().equals(actor.id()))
                    .map(ItemSeed::id)
                    .collect(Collectors.toSet());
            selected = dataSource.claims().stream()
                    .filter(claim -> ownedItemIds.contains(claim.itemId()))
                    .toList();
        } else {
            selected = dataSource.claims().stream()
                    .filter(claim -> claim.applicantId().equals(actor.id()))
                    .toList();
        }
        List<ClaimDetailView> views = selected.stream()
                .filter(claim -> filter == null || filter.name().equals(claim.status()))
                .sorted(claimComparator())
                .map(this::toView)
                .toList();
        return PageResult.of(views, page, size);
    }

    /**
     * 记录发布者/管理员查看某条记录收到的申请（包含私密证明）。
     */
    public PageResult<ClaimDetailView> listClaimsForItem(
            String authorizationHeader,
            String itemId,
            int page,
            int size
    ) {
        UserSeed actor = authGuard.requireUser(authorizationHeader);
        validatePage(page, size);
        ItemSeed item = dataSource.itemById(itemId)
                .orElseThrow(() -> new ResourceNotFoundException("记录不存在或当前不可见"));
        if ("HIDDEN".equals(item.visibilityStatus())
                && !item.ownerId().equals(actor.id())
                && !"ADMIN".equals(actor.role())) {
            throw new ResourceNotFoundException("记录不存在或当前不可见");
        }
        if (!"ADMIN".equals(actor.role()) && !item.ownerId().equals(actor.id())) {
            throw new ForbiddenException("仅记录发布者或管理员可查看收到的认领申请");
        }
        List<ClaimDetailView> views = dataSource.claims().stream()
                .filter(claim -> claim.itemId().equals(itemId))
                .sorted(claimComparator())
                .map(this::toView)
                .toList();
        return PageResult.of(views, page, size);
    }

    /**
     * 发布者/管理员处理申请：请求补充、拒绝或通过。
     */
    public ClaimDetailView decideClaim(String authorizationHeader, String claimId, ClaimDecisionRequest request) {
        UserSeed actor = authGuard.requireUser(authorizationHeader);
        ClaimAction action = ClaimAction.parse(request == null ? null : request.action());
        if (action == null) {
            throw BusinessRuleException.unprocessable(
                    "VALIDATION_ERROR", "action 仅支持 REQUEST_MORE_INFO、APPROVE 或 REJECT");
        }
        int expectedVersion = requiredVersion(request == null ? null : request.version());
        String decisionNote = optionalText(request == null ? null : request.decisionNote(), "decisionNote", 500);
        if (action != ClaimAction.APPROVE && decisionNote == null) {
            throw BusinessRuleException.unprocessable("VALIDATION_ERROR", "请求补充或拒绝时必须填写 decisionNote");
        }

        synchronized (stateLock) {
            ClaimSeed claim = dataSource.claimById(claimId)
                    .orElseThrow(() -> new ResourceNotFoundException("认领申请不存在"));
            ItemSeed item = dataSource.itemById(claim.itemId())
                    .orElseThrow(() -> new ResourceNotFoundException("记录不存在"));
            authGuard.requireOwnerOrAdmin(actor, item.ownerId());
            requireVersion(claim, expectedVersion);
            String now = now();

            return switch (action) {
                case REQUEST_MORE_INFO -> requestMoreInfo(claim, item, actor, decisionNote, now);
                case REJECT -> reject(claim, item, actor, decisionNote, now);
                case APPROVE -> approve(claim, item, actor, decisionNote, now);
            };
        }
    }

    /**
     * 申请人对 NEED_MORE_INFO 的申请补充证明，申请回到 PENDING。
     */
    public ClaimDetailView supplementClaim(
            String authorizationHeader,
            String claimId,
            ClaimSupplementRequest request
    ) {
        UserSeed actor = authGuard.requireUser(authorizationHeader);
        String supplementNote = requiredText(
                request == null ? null : request.supplementNote(), "supplementNote", 10, 800);
        int expectedVersion = requiredVersion(request == null ? null : request.version());
        synchronized (stateLock) {
            ClaimSeed claim = dataSource.claimById(claimId)
                    .orElseThrow(() -> new ResourceNotFoundException("认领申请不存在"));
            if (!claim.applicantId().equals(actor.id())) {
                throw new ForbiddenException("只有申请人可以补充证明");
            }
            requireVersion(claim, expectedVersion);
            if (!ClaimStatus.NEED_MORE_INFO.name().equals(claim.status())) {
                throw BusinessRuleException.conflict("INVALID_STATE_TRANSITION", "只有待补充材料的申请可以提交补充证明");
            }
            String now = now();
            ClaimSeed updated = dataSource.saveClaim(new ClaimSeed(
                    claim.id(), claim.itemId(), claim.applicantId(), claim.proofNote(), supplementNote,
                    ClaimStatus.PENDING.name(), claim.handlerId(), claim.decisionNote(), now,
                    claim.version() + 1, claim.createdAt(), now
            ));
            ItemSeed item = dataSource.itemById(claim.itemId())
                    .orElseThrow(() -> new ResourceNotFoundException("记录不存在"));
            notificationService.send(
                    item.ownerId(), "CLAIM_UPDATED", "认领申请已补充材料",
                    "“" + item.title() + "”的认领申请已补充说明，请继续核验。",
                    "CLAIM", claim.id()
            );
            return toView(updated);
        }
    }

    /**
     * 申请人撤回 PENDING / NEED_MORE_INFO 的申请；若记录因此没有活跃申请，则从 MATCHING 回退 OPEN。
     */
    public ClaimDetailView withdrawClaim(String authorizationHeader, String claimId, ClaimWithdrawRequest request) {
        UserSeed actor = authGuard.requireUser(authorizationHeader);
        int expectedVersion = requiredVersion(request == null ? null : request.version());
        String note = optionalText(request == null ? null : request.note(), "note", 300);
        synchronized (stateLock) {
            ClaimSeed claim = dataSource.claimById(claimId)
                    .orElseThrow(() -> new ResourceNotFoundException("认领申请不存在"));
            if (!claim.applicantId().equals(actor.id())) {
                throw new ForbiddenException("只有申请人可以撤回申请");
            }
            requireVersion(claim, expectedVersion);
            if (!isActive(claim.status())) {
                throw BusinessRuleException.conflict("INVALID_STATE_TRANSITION", "当前申请状态不允许撤回");
            }
            String now = now();
            ClaimSeed updated = dataSource.saveClaim(new ClaimSeed(
                    claim.id(), claim.itemId(), claim.applicantId(), claim.proofNote(), claim.supplementNote(),
                    ClaimStatus.WITHDRAWN.name(), claim.handlerId(),
                    note != null ? note : claim.decisionNote(),
                    now, claim.version() + 1, claim.createdAt(), now
            ));
            ItemSeed item = dataSource.itemById(claim.itemId())
                    .orElseThrow(() -> new ResourceNotFoundException("记录不存在"));
            rollbackItemIfNoActiveClaims(item, now);
            notificationService.send(
                    item.ownerId(), "CLAIM_UPDATED", "认领申请已撤回",
                    "“" + item.title() + "”的一条认领申请已由申请人撤回。",
                    "CLAIM", claim.id()
            );
            return toView(updated);
        }
    }

    private ClaimDetailView requestMoreInfo(
            ClaimSeed claim, ItemSeed item, UserSeed actor, String decisionNote, String now) {
        if (!ClaimStatus.PENDING.name().equals(claim.status())) {
            throw BusinessRuleException.conflict("INVALID_STATE_TRANSITION", "当前申请状态不允许请求补充");
        }
        ClaimSeed updated = dataSource.saveClaim(new ClaimSeed(
                claim.id(), claim.itemId(), claim.applicantId(), claim.proofNote(), claim.supplementNote(),
                ClaimStatus.NEED_MORE_INFO.name(), actor.id(), decisionNote, now,
                claim.version() + 1, claim.createdAt(), now
        ));
        notificationService.send(
                claim.applicantId(), "CLAIM_UPDATED", "请补充认领信息",
                "“" + item.title() + "”的认领申请需要你补充材料，请查看申请详情。",
                "CLAIM", claim.id()
        );
        return toView(updated);
    }

    private ClaimDetailView reject(
            ClaimSeed claim, ItemSeed item, UserSeed actor, String decisionNote, String now) {
        if (!isActive(claim.status())) {
            throw BusinessRuleException.conflict("INVALID_STATE_TRANSITION", "当前申请状态不允许拒绝");
        }
        ClaimSeed updated = dataSource.saveClaim(new ClaimSeed(
                claim.id(), claim.itemId(), claim.applicantId(), claim.proofNote(), claim.supplementNote(),
                ClaimStatus.REJECTED.name(), actor.id(), decisionNote, now,
                claim.version() + 1, claim.createdAt(), now
        ));
        ItemSeed currentItem = dataSource.itemById(claim.itemId())
                .orElseThrow(() -> new ResourceNotFoundException("记录不存在"));
        rollbackItemIfNoActiveClaims(currentItem, now);
        notificationService.send(
                claim.applicantId(), "CLAIM_UPDATED", "认领申请未通过",
                "你对“" + item.title() + "”的认领申请未通过。",
                "CLAIM", claim.id()
        );
        return toView(updated);
    }

    private ClaimDetailView approve(
            ClaimSeed claim, ItemSeed item, UserSeed actor, String decisionNote, String now) {
        if (!ClaimStatus.PENDING.name().equals(claim.status())) {
            throw BusinessRuleException.conflict("INVALID_STATE_TRANSITION", "只有待处理的申请可以通过");
        }
        if (!isClaimableStatus(item.status())) {
            throw BusinessRuleException.conflict("INVALID_STATE_TRANSITION", "当前记录状态不允许通过认领申请");
        }
        ClaimSeed approved = dataSource.saveClaim(new ClaimSeed(
                claim.id(), claim.itemId(), claim.applicantId(), claim.proofNote(), claim.supplementNote(),
                ClaimStatus.APPROVED.name(), actor.id(), decisionNote, now,
                claim.version() + 1, claim.createdAt(), now
        ));

        // 同一条记录只允许一个 APPROVED：通过后其余活跃申请自动 REJECTED。
        List<ClaimSeed> otherActiveClaims = dataSource.claims().stream()
                .filter(candidate -> candidate.itemId().equals(item.id())
                        && !candidate.id().equals(claim.id())
                        && isActive(candidate.status()))
                .toList();
        for (ClaimSeed other : otherActiveClaims) {
            dataSource.saveClaim(new ClaimSeed(
                    other.id(), other.itemId(), other.applicantId(), other.proofNote(), other.supplementNote(),
                    ClaimStatus.REJECTED.name(), actor.id(),
                    "该记录已通过其他认领申请，系统自动关闭。", now,
                    other.version() + 1, other.createdAt(), now
            ));
            notificationService.send(
                    other.applicantId(), "CLAIM_UPDATED", "认领申请已关闭",
                    "“" + item.title() + "”已有其他申请通过，你的申请已自动关闭。",
                    "CLAIM", other.id()
            );
        }

        dataSource.saveItem(withItemStatus(item, RETURNED, now));
        notificationService.send(
                claim.applicantId(), "CLAIM_UPDATED", "认领申请已通过",
                "你对“" + item.title() + "”的认领申请已通过。",
                "CLAIM", claim.id()
        );
        String actorLabel = "ADMIN".equals(actor.role()) ? "管理员" : "发布者";
        dataSource.appendAuditLog(new AuditLogSeed(
                UUID.randomUUID().toString(), actor.id(), "CLAIM_APPROVE", "CLAIM", claim.id(),
                actorLabel + "通过认领申请并完成归还",
                Map.of(
                        "from", ClaimStatus.PENDING.name(),
                        "to", ClaimStatus.APPROVED.name(),
                        "itemStatus", RETURNED,
                        "itemId", item.id()
                ),
                now
        ));
        return toView(approved);
    }

    private void rollbackItemIfNoActiveClaims(ItemSeed item, String now) {
        if (!MATCHING.equals(item.status())) {
            return;
        }
        boolean stillActive = dataSource.claims().stream()
                .anyMatch(claim -> claim.itemId().equals(item.id()) && isActive(claim.status()));
        if (!stillActive) {
            dataSource.saveItem(withItemStatus(item, OPEN, now));
        }
    }

    private ItemSeed withItemStatus(ItemSeed item, String status, String now) {
        return new ItemSeed(
                item.id(), item.ownerId(), item.itemType(), item.categoryId(), item.title(),
                item.publicDescription(), item.privateHints(), item.occurredStartAt(), item.occurredEndAt(),
                item.locationText(), item.locationCode(), item.contactPolicy(), status, item.visibilityStatus(),
                item.reviewNote(), item.reviewedBy(), item.reviewedAt(), item.closedReason(),
                item.version() + 1, item.createdAt(), now
        );
    }

    private ClaimDetailView toView(ClaimSeed claim) {
        ItemSeed item = dataSource.itemById(claim.itemId())
                .orElseThrow(() -> new IllegalStateException("认领申请关联的记录不存在：" + claim.itemId()));
        ItemSummaryView summary = catalogService.summaryFor(item);
        UserSummary applicant = userSummary(claim.applicantId());
        UserSummary handler = claim.handlerId() == null ? null : userSummary(claim.handlerId());
        return new ClaimDetailView(
                claim.id(), summary, applicant, claim.proofNote(), claim.supplementNote(),
                claim.status(), handler, claim.decisionNote(), claim.handledAt(), claim.version(),
                claim.createdAt(), claim.updatedAt()
        );
    }

    private UserSummary userSummary(String userId) {
        UserSeed user = dataSource.userById(userId)
                .orElseThrow(() -> new IllegalStateException("数据源中的用户不存在：" + userId));
        return new UserSummary(user.id(), user.displayName(), user.avatarUrl());
    }

    private void ensureVisibleTo(ItemSeed item, UserSeed actor) {
        if ("HIDDEN".equals(item.visibilityStatus())
                && !item.ownerId().equals(actor.id())
                && !"ADMIN".equals(actor.role())) {
            throw new ResourceNotFoundException("记录不存在或当前不可见");
        }
    }

    private boolean isClaimableStatus(String status) {
        return OPEN.equals(status) || MATCHING.equals(status);
    }

    private boolean isActive(String status) {
        ClaimStatus parsed = ClaimStatus.parse(status);
        return parsed != null && parsed.active();
    }

    private Comparator<ClaimSeed> claimComparator() {
        return Comparator.comparing(ClaimSeed::createdAt).reversed()
                .thenComparing(ClaimSeed::id, Comparator.reverseOrder());
    }

    private void validatePage(int page, int size) {
        if (page < 1 || size < 1 || size > 100) {
            throw BusinessRuleException.unprocessable("VALIDATION_ERROR", "分页参数需满足 page>=1 且 1<=size<=100");
        }
    }

    private String requiredText(String raw, String field, int minLength, int maxLength) {
        String value = raw == null ? "" : raw.trim();
        if (value.length() < minLength || value.length() > maxLength) {
            throw BusinessRuleException.unprocessable(
                    "VALIDATION_ERROR", field + " 长度需为 " + minLength + "–" + maxLength + " 个字符");
        }
        return value;
    }

    private String optionalText(String raw, String field, int maxLength) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim();
        if (value.isEmpty()) {
            return null;
        }
        if (value.length() > maxLength) {
            throw BusinessRuleException.unprocessable(
                    "VALIDATION_ERROR", field + " 不能超过 " + maxLength + " 个字符");
        }
        return value;
    }

    private int requiredVersion(Integer version) {
        if (version == null) {
            throw BusinessRuleException.unprocessable("VALIDATION_ERROR", "version 不能为空");
        }
        if (version < 0) {
            throw BusinessRuleException.unprocessable("VALIDATION_ERROR", "version 不能小于 0");
        }
        return version;
    }

    private void requireVersion(ClaimSeed claim, int expectedVersion) {
        if (claim.version() != expectedVersion) {
            throw BusinessRuleException.conflict("VERSION_CONFLICT", "申请已被其他操作更新，请刷新后重试");
        }
    }

    private String now() {
        return Instant.now().truncatedTo(ChronoUnit.SECONDS).toString();
    }
}
