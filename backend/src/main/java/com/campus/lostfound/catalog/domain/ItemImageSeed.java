package com.campus.lostfound.catalog.domain;

public record ItemImageSeed(
        String id,
        String itemId,
        String url,
        String thumbnailUrl,
        String contentType,
        long sizeBytes,
        int sortOrder
) {
}
