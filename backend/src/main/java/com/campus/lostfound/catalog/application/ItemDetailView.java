package com.campus.lostfound.catalog.application;

import com.campus.lostfound.catalog.domain.CategoryView;

import java.util.List;

public record ItemDetailView(
        String id,
        String itemType,
        CategoryView category,
        String title,
        String publicDescription,
        String occurredStartAt,
        String occurredEndAt,
        String locationText,
        String locationCode,
        String contactPolicy,
        String status,
        String visibilityStatus,
        UserSummary owner,
        String coverImageUrl,
        String createdAt,
        String updatedAt,
        int version,
        List<ItemImageView> images,
        boolean claimable,
        String claimDisabledReason
) {
}
