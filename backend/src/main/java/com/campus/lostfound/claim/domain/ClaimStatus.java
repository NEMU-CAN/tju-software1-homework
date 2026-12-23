package com.campus.lostfound.claim.domain;

import java.util.Locale;

/**
 * 认领申请状态。活跃申请（PENDING / NEED_MORE_INFO）占用记录的可认领状态。
 */
public enum ClaimStatus {
    PENDING,
    NEED_MORE_INFO,
    APPROVED,
    REJECTED,
    WITHDRAWN;

    public boolean active() {
        return this == PENDING || this == NEED_MORE_INFO;
    }

    /**
     * 解析外部传入的状态值，非法值返回 null，由调用方决定错误响应。
     */
    public static ClaimStatus parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return ClaimStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}
