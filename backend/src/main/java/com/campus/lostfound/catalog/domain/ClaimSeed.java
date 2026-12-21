package com.campus.lostfound.catalog.domain;

public record ClaimSeed(
        String id,
        String itemId,
        String applicantId,
        String proofNote,
        String supplementNote,
        String status,
        String handlerId,
        String decisionNote,
        String handledAt,
        int version,
        String createdAt,
        String updatedAt
) {
}
