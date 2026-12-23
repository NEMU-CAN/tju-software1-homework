package com.campus.lostfound.item.application;

import com.campus.lostfound.catalog.application.ItemImageView;
import com.campus.lostfound.catalog.application.UserSummary;
import com.campus.lostfound.catalog.domain.CategoryView;

import java.util.List;

/** 仅发布者和管理员可见，不能用于公开目录。 */
public record OwnedItemDetail(
        String id, String itemType, CategoryView category, String title, String publicDescription,
        String occurredStartAt, String occurredEndAt, String locationText, String locationCode,
        String contactPolicy, String status, String visibilityStatus, UserSummary owner,
        String coverImageUrl, String createdAt, String updatedAt, int version,
        List<ItemImageView> images, boolean claimable, String claimDisabledReason,
        String privateHints, String reviewNote, String closedReason, long activeClaimCount
) {}
