package com.campus.lostfound.catalog.application;

import com.campus.lostfound.catalog.domain.CategoryView;

public record ItemSummaryView(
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
        int version
) {
}
