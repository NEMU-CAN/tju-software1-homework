package com.campus.lostfound.item.application;

import com.campus.lostfound.auth.security.AuthGuard;
import com.campus.lostfound.catalog.application.ItemImageView;
import com.campus.lostfound.catalog.application.UserSummary;
import com.campus.lostfound.catalog.domain.*;
import com.campus.lostfound.common.api.PageMeta;
import com.campus.lostfound.common.api.PageResult;
import com.campus.lostfound.common.exception.ResourceNotFoundException;
import com.campus.lostfound.item.domain.ItemRules;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ItemService {
    private final CatalogDataSource data;
    private final AuthGuard authGuard;

    public ItemService(CatalogDataSource data, AuthGuard authGuard) {
        this.data = data;
        this.authGuard = authGuard;
    }

    public OwnedItemDetail create(String auth, ItemUpsertRequest body) {
        UserSeed actor = authGuard.requireUser(auth);
        synchronized (data) {
            return saveForm(actor, body, null);
        }
    }

    // 与 JSON 数据源共用监视器，使读取、校验版本、写回及关联变更对其他线程不可分割。
    public OwnedItemDetail update(String auth, String id, ItemUpsertRequest body) {
        UserSeed actor = authGuard.requireUser(auth);
        synchronized (data) {
            ItemSeed current = writable(actor, id, body.version());
            return saveForm(actor, body, current);
        }
    }

    private ItemSeed writable(UserSeed actor, String id, Number version) {
        ItemSeed item = data.itemById(id).orElseThrow(() -> new ResourceNotFoundException("记录不存在"));
        authGuard.requireOwnerOrAdmin(actor, item.ownerId());
        ItemRules.checkChange(item, version);
        return item;
    }

    private OwnedItemDetail saveForm(UserSeed actor, ItemUpsertRequest body, ItemSeed old) {
        if (data.categories().stream().noneMatch(c -> c.enabled() && c.id().equals(body.categoryId()))) {
            throw ItemRules.invalid("分类不存在或已停用");
        }
        Instant start = ItemRules.parseTime(body.occurredStartAt());
        Instant end = ItemRules.parseTime(body.occurredEndAt());
        if (start.isAfter(end)) {
            throw ItemRules.invalid("事件开始时间不能晚于结束时间");
        }
        boolean creating = old == null;
        String id = creating ? UUID.randomUUID().toString() : old.id();
        // 图片端口只读：允许省略或原样回传，不允许借用其他记录图片或静默丢弃变更。
        if (body.imageIds() != null && !body.imageIds().equals(images(id).stream().map(ItemImageView::id).toList())) {
            throw ItemRules.invalid("暂不支持增删或调整图片");
        }
        boolean pending = creating || "REJECTED".equals(old.status());
        String now = Instant.now().toString();
        ItemSeed item = new ItemSeed(id, creating ? actor.id() : old.ownerId(), body.itemType(),
                body.categoryId(), body.title(), body.publicDescription(), body.privateHints(),
                start.toString(), end.toString(), body.locationText(), body.locationCode(), body.contactPolicy(),
                pending ? "PENDING_REVIEW" : old.status(), creating ? "PUBLIC" : old.visibilityStatus(),
                pending ? null : old.reviewNote(), pending ? null : old.reviewedBy(), pending ? null : old.reviewedAt(),
                null, creating ? 0 : old.version() + 1, creating ? now : old.createdAt(), now);
        return detail(data.saveItem(item));
    }

    public OwnedItemDetail close(String auth, String id, String reason, Number version) {
        UserSeed actor = authGuard.requireUser(auth);
        synchronized (data) {
            ItemSeed old = writable(actor, id, version);
            String now = Instant.now().toString();
            ItemSeed closed = new ItemSeed(id, old.ownerId(), old.itemType(), old.categoryId(), old.title(),
                    old.publicDescription(), old.privateHints(), old.occurredStartAt(), old.occurredEndAt(),
                    old.locationText(), old.locationCode(), old.contactPolicy(), "CLOSED", old.visibilityStatus(),
                    old.reviewNote(), old.reviewedBy(), old.reviewedAt(), reason, old.version() + 1, old.createdAt(), now);
            data.saveItem(closed);
            int ended = 0;
            for (ClaimSeed claim : data.claims()) {
                if (!id.equals(claim.itemId()) || !ItemRules.active(claim)) {
                    continue;
                }
                data.saveClaim(new ClaimSeed(claim.id(), id, claim.applicantId(), claim.proofNote(),
                        claim.supplementNote(), "REJECTED", actor.id(), "记录已关闭，申请自动结束", now,
                        claim.version() + 1, claim.createdAt(), now));
                ended++;
            }
            data.appendAuditLog(new AuditLogSeed(UUID.randomUUID().toString(), actor.id(), "ITEM_CLOSED",
                    "ITEM", id, "关闭记录", Map.of("previousStatus", old.status(), "endedClaims", ended), now));
            return detail(closed);
        }
    }

    public PageResult<OwnedItemDetail> mine(String auth, String status, int page, int size) {
        UserSeed actor = authGuard.requireUser(auth);
        ItemRules.checkQuery(status, page, size);
        synchronized (data) {
            List<ItemSeed> rows = data.items().stream()
                    .filter(item -> actor.id().equals(item.ownerId()))
                    .filter(item -> status == null || status.equals(item.status()))
                    .sorted(Comparator.comparing((ItemSeed item) -> Instant.parse(item.createdAt())).reversed()
                            .thenComparing(ItemSeed::id))
                    .toList();
            List<OwnedItemDetail> content = rows.stream().skip((long) (page - 1) * size).limit(size)
                    .map(this::detail).toList();
            return new PageResult<>(content, new PageMeta(page, size, rows.size(), Math.ceilDiv(rows.size(), size)));
        }
    }

    private List<ItemImageView> images(String id) {
        return data.images().stream().filter(image -> id.equals(image.itemId()))
                .sorted(Comparator.comparingInt(ItemImageSeed::sortOrder))
                .map(image -> new ItemImageView(image.id(), image.url(), image.thumbnailUrl())).toList();
    }

    private OwnedItemDetail detail(ItemSeed item) {
        UserSeed owner = data.userById(item.ownerId()).orElseThrow();
        CategoryView category = data.categories().stream().filter(c -> c.id().equals(item.categoryId()))
                .findFirst().orElseThrow();
        List<ItemImageView> images = images(item.id());
        long active = data.claims().stream().filter(c -> item.id().equals(c.itemId())).filter(ItemRules::active).count();
        return new OwnedItemDetail(item.id(), item.itemType(), category, item.title(), item.publicDescription(),
                item.occurredStartAt(), item.occurredEndAt(), item.locationText(), item.locationCode(),
                item.contactPolicy(), item.status(), item.visibilityStatus(),
                new UserSummary(owner.id(), owner.displayName(), owner.avatarUrl()),
                images.isEmpty() ? null : images.getFirst().thumbnailUrl(), item.createdAt(), item.updatedAt(),
                item.version(), images, false, "记录维护页不支持发起认领", item.privateHints(), item.reviewNote(),
                item.closedReason(), active);
    }
}
