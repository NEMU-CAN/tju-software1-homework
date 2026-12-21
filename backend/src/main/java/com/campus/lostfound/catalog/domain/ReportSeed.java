package com.campus.lostfound.catalog.domain;

public record ReportSeed(
        String id,
        String reporterId,
        String itemId,
        String reasonCode,
        String description,
        String status,
        String handlerId,
        String resolutionAction,
        String resolutionNote,
        String createdAt,
        String resolvedAt
) {
}
