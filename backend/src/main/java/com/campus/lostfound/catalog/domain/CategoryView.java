package com.campus.lostfound.catalog.domain;

public record CategoryView(
        String id,
        String code,
        String name,
        String icon,
        int sortOrder,
        boolean enabled
) {
}
