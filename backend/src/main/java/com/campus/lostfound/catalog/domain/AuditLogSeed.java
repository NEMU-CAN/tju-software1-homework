package com.campus.lostfound.catalog.domain;

import java.util.Map;

public record AuditLogSeed(
        String id,
        String actorId,
        String action,
        String targetType,
        String targetId,
        String summary,
        Map<String, Object> metadata,
        String createdAt
) {
}
