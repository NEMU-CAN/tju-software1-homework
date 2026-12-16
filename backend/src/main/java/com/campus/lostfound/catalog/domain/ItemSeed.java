package com.campus.lostfound.catalog.domain;

public record ItemSeed(
        String id,
        String ownerId,
        String itemType,
        String categoryId,
        String title,
        String publicDescription,
        String privateHints,
        String occurredStartAt,
        String occurredEndAt,
        String locationText,
        String locationCode,
        String contactPolicy,
        String status,
        String visibilityStatus,
        String reviewNote,
        String reviewedBy,
        String reviewedAt,
        String closedReason,
        int version,
        String createdAt,
        String updatedAt
) {
}
