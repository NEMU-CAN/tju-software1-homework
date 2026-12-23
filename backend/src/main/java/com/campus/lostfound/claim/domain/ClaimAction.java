package com.campus.lostfound.claim.domain;

import java.util.Locale;

/** 认领申请的处理动作。 */
public enum ClaimAction {
    REQUEST_MORE_INFO,
    APPROVE,
    REJECT;

    public static ClaimAction parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return ClaimAction.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}
