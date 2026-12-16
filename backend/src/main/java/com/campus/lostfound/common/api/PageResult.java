package com.campus.lostfound.common.api;

import java.util.List;

public record PageResult<T>(List<T> content, PageMeta page) {

    public static <T> PageResult<T> of(List<T> all, int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        int from = Math.min((safePage - 1) * safeSize, all.size());
        int to = Math.min(from + safeSize, all.size());
        int totalPages = all.isEmpty() ? 0 : (int) Math.ceil((double) all.size() / safeSize);
        return new PageResult<>(
                List.copyOf(all.subList(from, to)),
                new PageMeta(safePage, safeSize, all.size(), totalPages)
        );
    }
}
