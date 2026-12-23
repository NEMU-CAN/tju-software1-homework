package com.campus.lostfound.claim.application;

import com.campus.lostfound.catalog.application.ItemSummaryView;
import com.campus.lostfound.catalog.application.UserSummary;

/**
 * 认领申请对外视图。proofNote / supplementNote 属于私密字段，只能出现在相关方接口中。
 */
public record ClaimDetailView(
        String id,
        ItemSummaryView item,
        UserSummary applicant,
        String proofNote,
        String supplementNote,
        String status,
        UserSummary handler,
        String decisionNote,
        String handledAt,
        int version,
        String createdAt,
        String updatedAt
) {
}
