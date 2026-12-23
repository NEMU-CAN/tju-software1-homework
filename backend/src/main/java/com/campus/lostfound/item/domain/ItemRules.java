package com.campus.lostfound.item.domain;

import com.campus.lostfound.catalog.domain.ClaimSeed;
import com.campus.lostfound.catalog.domain.ItemSeed;
import com.campus.lostfound.common.exception.BusinessRuleException;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Set;

public final class ItemRules {
    private static final Set<String> STATUSES = Set.of(
            "PENDING_REVIEW", "REJECTED", "OPEN", "MATCHING", "RETURNED", "CLOSED");

    private ItemRules() {}

    public static void checkQuery(String status, int page, int size) {
        if (status != null && !STATUSES.contains(status)) {
            throw invalid("记录状态不正确");
        }
        if (page < 1 || size < 1 || size > 100) {
            throw invalid("页码至少为 1，每页数量须为 1–100");
        }
    }

    public static Instant parseTime(String value) {
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException ex) {
            throw invalid("事件时间须为带时区的 ISO 8601 时间");
        }
    }

    public static void checkChange(ItemSeed item, Number version) {
        // 避免小数经反序列化截断后意外匹配旧版本。
        if (!(version instanceof Integer expected) || expected < 0) {
            throw invalid("version 必须为非负整数");
        }
        if (expected != item.version()) {
            throw BusinessRuleException.conflict("VERSION_CONFLICT", "记录已更新，请刷新后重试");
        }
        if ("RETURNED".equals(item.status()) || "CLOSED".equals(item.status())) {
            throw BusinessRuleException.conflict("INVALID_STATE_TRANSITION", "已归还或已关闭的记录不可再操作");
        }
    }

    public static boolean active(ClaimSeed claim) {
        return "PENDING".equals(claim.status()) || "NEED_MORE_INFO".equals(claim.status());
    }

    public static BusinessRuleException invalid(String message) {
        return BusinessRuleException.unprocessable("VALIDATION_ERROR", message);
    }
}
