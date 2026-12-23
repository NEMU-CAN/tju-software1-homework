package com.campus.lostfound.claim;

import com.campus.lostfound.catalog.domain.AuditLogSeed;
import com.campus.lostfound.catalog.domain.CatalogDataSource;
import com.campus.lostfound.catalog.domain.ClaimSeed;
import com.campus.lostfound.catalog.domain.ItemSeed;
import com.campus.lostfound.catalog.domain.NotificationSeed;
import com.campus.lostfound.claim.application.ClaimDecisionRequest;
import com.campus.lostfound.claim.application.ClaimService;
import com.campus.lostfound.common.exception.BusinessRuleException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ClaimFlowTests {

    private static final String ITEM1 = "10000000-0000-4000-8000-000000000001"; // FOUND MATCHING, owner demo_chen
    private static final String ITEM2 = "10000000-0000-4000-8000-000000000002"; // LOST OPEN
    private static final String ITEM5 = "10000000-0000-4000-8000-000000000005"; // FOUND HIDDEN, owner demo_chen
    private static final String ITEM6 = "10000000-0000-4000-8000-000000000006"; // FOUND RETURNED
    private static final String ITEM8 = "10000000-0000-4000-8000-000000000008"; // FOUND OPEN, owner demo_zhou
    private static final String CLAIM1 = "30000000-0000-4000-8000-000000000001"; // item1, demo_zhou, PENDING, v0
    private static final String CLAIM2 = "30000000-0000-4000-8000-000000000002"; // item1, demo_wu, NEED_MORE_INFO, v1
    private static final String CLAIM3 = "30000000-0000-4000-8000-000000000003"; // item6, demo_chen, APPROVED, v1
    private static final String CLAIM4 = "30000000-0000-4000-8000-000000000004"; // item8, demo_wu, PENDING, v0
    private static final String CHEN_ID = "22222222-2222-4222-8222-222222222222";
    private static final String ZHOU_ID = "33333333-3333-4333-8333-333333333333";
    private static final String WU_ID = "55555555-5555-4555-8555-555555555555";
    private static final String CHEN = "Bearer mock.demo_chen.token";
    private static final String ZHOU = "Bearer mock.demo_zhou.token";
    private static final String LIN = "Bearer mock.demo_lin.token";
    private static final String WU = "Bearer mock.demo_wu.token";
    private static final String PROOF = "我在图书馆一楼遗失黑色折叠伞，伞套内侧标签有两个英文字母，可线下进一步说明。";
    private static final String PROOF_JSON = "{\"proofNote\":\"" + PROOF + "\"}";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CatalogDataSource dataSource;

    @Autowired
    private ClaimService claimService;

    @BeforeEach
    void resetBefore() {
        dataSource.reset();
    }

    @AfterEach
    void resetAfter() {
        dataSource.reset();
    }

    @Test
    void createClaimMovesOpenItemToMatchingAndNotifiesOwner() throws Exception {
        int claimsBefore = dataSource.claims().size();
        int notificationsBefore = dataSource.notifications().size();

        MvcResult result = mockMvc.perform(post("/api/v1/items/" + ITEM8 + "/claims")
                        .header("Authorization", CHEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"proofNote\":\"  " + PROOF + "  \"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.version").value(0))
                .andExpect(jsonPath("$.data.applicant.displayName").value("陈同学"))
                .andExpect(jsonPath("$.data.item.id").value(ITEM8))
                .andExpect(jsonPath("$.data.item.status").value("MATCHING"))
                .andExpect(jsonPath("$.data.proofNote").value(PROOF))
                .andReturn();

        JsonNode data = objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
        String claimId = data.path("id").asText();

        assertEquals(claimsBefore + 1, dataSource.claims().size());
        ItemSeed item = dataSource.itemById(ITEM8).orElseThrow();
        assertEquals("MATCHING", item.status());
        assertEquals(2, item.version());
        NotificationSeed notification = dataSource.notifications().stream()
                .filter(candidate -> candidate.targetId().equals(claimId))
                .findFirst()
                .orElseThrow();
        assertEquals("CLAIM_SUBMITTED", notification.type());
        assertEquals("CLAIM", notification.targetType());
        assertEquals(ZHOU_ID, notification.recipientId());
        assertFalse(notification.isRead());
        assertEquals(notificationsBefore + 1, dataSource.notifications().size());
    }

    @Test
    void cannotClaimOwnItem() throws Exception {
        int claimsBefore = dataSource.claims().size();
        mockMvc.perform(post("/api/v1/items/" + ITEM1 + "/claims")
                        .header("Authorization", CHEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PROOF_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CANNOT_CLAIM_OWN_ITEM"));
        assertEquals(claimsBefore, dataSource.claims().size());
    }

    @Test
    void duplicateActiveClaimIsRejectedForPendingAndNeedMoreInfo() throws Exception {
        mockMvc.perform(post("/api/v1/items/" + ITEM1 + "/claims")
                        .header("Authorization", ZHOU)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PROOF_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("DUPLICATE_ACTIVE_CLAIM"));

        mockMvc.perform(post("/api/v1/items/" + ITEM1 + "/claims")
                        .header("Authorization", WU)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PROOF_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("DUPLICATE_ACTIVE_CLAIM"));
    }

    @Test
    void nonClaimableItemsAndValidationErrorsAreRejected() throws Exception {
        // LOST 不是拾获记录
        mockMvc.perform(post("/api/v1/items/" + ITEM2 + "/claims")
                        .header("Authorization", LIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PROOF_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("ITEM_NOT_CLAIMABLE"));

        // RETURNED 终态不可认领
        mockMvc.perform(post("/api/v1/items/" + ITEM6 + "/claims")
                        .header("Authorization", WU)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PROOF_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("ITEM_NOT_CLAIMABLE"));

        // HIDDEN 对普通用户按"不可见"处理，返回 404 以免泄露记录存在
        mockMvc.perform(post("/api/v1/items/" + ITEM5 + "/claims")
                        .header("Authorization", LIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PROOF_JSON))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"));

        // proofNote 20-800 字符
        mockMvc.perform(post("/api/v1/items/" + ITEM8 + "/claims")
                        .header("Authorization", LIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"proofNote\":\"太短\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));

        // 未登录
        mockMvc.perform(post("/api/v1/items/" + ITEM8 + "/claims")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PROOF_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void approvalEndsOtherClaimsAndMarksItemReturned() throws Exception {
        int auditBefore = dataSource.auditLogs().size();
        int notificationsBefore = dataSource.notifications().size();

        mockMvc.perform(patch("/api/v1/claims/" + CLAIM1 + "/decision")
                        .header("Authorization", CHEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"APPROVE\",\"decisionNote\":\"特征核验一致\",\"version\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.version").value(1))
                .andExpect(jsonPath("$.data.handler.displayName").value("陈同学"))
                .andExpect(jsonPath("$.data.decisionNote").value("特征核验一致"))
                .andExpect(jsonPath("$.data.item.status").value("RETURNED"));

        ClaimSeed approved = dataSource.claimById(CLAIM1).orElseThrow();
        assertEquals("APPROVED", approved.status());
        assertEquals(1, approved.version());
        assertEquals(CHEN_ID, approved.handlerId());

        ClaimSeed other = dataSource.claimById(CLAIM2).orElseThrow();
        assertEquals("REJECTED", other.status());
        assertEquals(2, other.version());
        assertEquals(CHEN_ID, other.handlerId());
        assertTrue(other.decisionNote().contains("自动关闭"));

        ItemSeed item = dataSource.itemById(ITEM1).orElseThrow();
        assertEquals("RETURNED", item.status());
        assertEquals(3, item.version());

        assertEquals(auditBefore + 1, dataSource.auditLogs().size());
        AuditLogSeed audit = dataSource.auditLogs().getLast();
        assertEquals("CLAIM_APPROVE", audit.action());
        assertEquals("CLAIM", audit.targetType());
        assertEquals(CLAIM1, audit.targetId());
        assertEquals(CHEN_ID, audit.actorId());
        assertEquals("RETURNED", audit.metadata().get("itemStatus"));

        assertEquals(notificationsBefore + 2, dataSource.notifications().size());
        // 被拒绝的另一位申请人也收到通知
        assertTrue(dataSource.notifications().stream()
                .anyMatch(notification -> notification.recipientId().equals(WU_ID)
                        && notification.content().contains("自动关闭")));

        // 已归还的记录不再可认领
        mockMvc.perform(post("/api/v1/items/" + ITEM1 + "/claims")
                        .header("Authorization", LIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PROOF_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("ITEM_NOT_CLAIMABLE"));
    }

    @Test
    void decisionEnforcesOwnershipVersionAndRequiredNote() throws Exception {
        // 申请人本人无权处理申请
        mockMvc.perform(patch("/api/v1/claims/" + CLAIM1 + "/decision")
                        .header("Authorization", ZHOU)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"REQUEST_MORE_INFO\",\"decisionNote\":\"请补充\",\"version\":0}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));

        // 版本冲突
        mockMvc.perform(patch("/api/v1/claims/" + CLAIM1 + "/decision")
                        .header("Authorization", CHEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"REJECT\",\"decisionNote\":\"特征不符\",\"version\":99}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("VERSION_CONFLICT"));

        // 请求补充缺少 decisionNote
        mockMvc.perform(patch("/api/v1/claims/" + CLAIM1 + "/decision")
                        .header("Authorization", CHEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"REQUEST_MORE_INFO\",\"version\":0}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));

        // 非法 action
        mockMvc.perform(patch("/api/v1/claims/" + CLAIM1 + "/decision")
                        .header("Authorization", CHEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"UNKNOWN\",\"version\":0}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));

        // 正常请求补充
        mockMvc.perform(patch("/api/v1/claims/" + CLAIM1 + "/decision")
                        .header("Authorization", CHEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"REQUEST_MORE_INFO\",\"decisionNote\":\"请补充伞套标签颜色\",\"version\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("NEED_MORE_INFO"))
                .andExpect(jsonPath("$.data.version").value(1))
                .andExpect(jsonPath("$.data.handler.displayName").value("陈同学"));

        assertTrue(dataSource.notifications().stream()
                .anyMatch(notification -> notification.recipientId().equals(ZHOU_ID)
                        && notification.title().equals("请补充认领信息")));
    }

    @Test
    void supplementReturnsNeedMoreInfoClaimToPending() throws Exception {
        // 非申请人不能补充
        mockMvc.perform(post("/api/v1/claims/" + CLAIM2 + "/supplement")
                        .header("Authorization", CHEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"supplementNote\":\"补充说明：标签字母是 AB。\",\"version\":1}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));

        // 版本冲突
        mockMvc.perform(post("/api/v1/claims/" + CLAIM2 + "/supplement")
                        .header("Authorization", WU)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"supplementNote\":\"补充说明：标签字母是 AB。\",\"version\":0}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("VERSION_CONFLICT"));

        // 正常补充
        mockMvc.perform(post("/api/v1/claims/" + CLAIM2 + "/supplement")
                        .header("Authorization", WU)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"supplementNote\":\"补充说明：标签字母是 AB。\",\"version\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.version").value(2))
                .andExpect(jsonPath("$.data.supplementNote").value("补充说明：标签字母是 AB。"));

        assertTrue(dataSource.notifications().stream()
                .anyMatch(notification -> notification.recipientId().equals(CHEN_ID)
                        && notification.title().equals("认领申请已补充材料")));

        // 已通过的申请不能再补充
        mockMvc.perform(post("/api/v1/claims/" + CLAIM3 + "/supplement")
                        .header("Authorization", CHEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"supplementNote\":\"补充说明：标签字母是 AB。\",\"version\":1}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("INVALID_STATE_TRANSITION"));
    }

    @Test
    void withdrawRollsBackItemOnlyWhenNoActiveClaimsRemain() throws Exception {
        // 非申请人不能撤回
        mockMvc.perform(post("/api/v1/claims/" + CLAIM1 + "/withdraw")
                        .header("Authorization", CHEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":0}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));

        // 撤回 claim1 后 claim2 仍是活跃申请，记录保持 MATCHING
        mockMvc.perform(post("/api/v1/claims/" + CLAIM1 + "/withdraw")
                        .header("Authorization", ZHOU)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":0,\"note\":\"先不认领了\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("WITHDRAWN"))
                .andExpect(jsonPath("$.data.version").value(1));
        assertEquals("MATCHING", dataSource.itemById(ITEM1).orElseThrow().status());
        assertEquals(2, dataSource.itemById(ITEM1).orElseThrow().version());

        // 最后一个活跃申请撤回后，记录从 MATCHING 回退 OPEN
        mockMvc.perform(post("/api/v1/claims/" + CLAIM2 + "/withdraw")
                        .header("Authorization", WU)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("WITHDRAWN"))
                .andExpect(jsonPath("$.data.version").value(2));
        ItemSeed item = dataSource.itemById(ITEM1).orElseThrow();
        assertEquals("OPEN", item.status());
        assertEquals(3, item.version());

        // 已通过的申请不能撤回
        mockMvc.perform(post("/api/v1/claims/" + CLAIM3 + "/withdraw")
                        .header("Authorization", CHEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":1}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("INVALID_STATE_TRANSITION"));
    }

    @Test
    void listsEnforceScopeAndProofNotePermissions() throws Exception {
        // 我提交的申请：demo_wu 有 claim2、claim4
        mockMvc.perform(get("/api/v1/me/claims")
                        .header("Authorization", WU))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[0].id").value(CLAIM4))
                .andExpect(jsonPath("$.data.content[0].proofNote").isNotEmpty());

        mockMvc.perform(get("/api/v1/me/claims")
                        .header("Authorization", WU)
                        .param("status", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].id").value(CLAIM4));

        // 我收到的申请：demo_chen 名下有 item1 的两条申请
        mockMvc.perform(get("/api/v1/me/claims")
                        .header("Authorization", CHEN)
                        .param("scope", "received"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[0].id").value(CLAIM1));

        // demo_zhou 名下有 item8 的 claim4
        mockMvc.perform(get("/api/v1/me/claims")
                        .header("Authorization", ZHOU)
                        .param("scope", "received"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].id").value(CLAIM4));

        // 记录发布者可查看收到的申请（含 proofNote）
        mockMvc.perform(get("/api/v1/items/" + ITEM1 + "/claims")
                        .header("Authorization", CHEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[0].proofNote").isNotEmpty());

        // 非发布者不能查看别人记录收到的申请
        mockMvc.perform(get("/api/v1/items/" + ITEM1 + "/claims")
                        .header("Authorization", LIN))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));

        // 隐藏记录对非发布者返回 404
        mockMvc.perform(get("/api/v1/items/" + ITEM5 + "/claims")
                        .header("Authorization", LIN))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"));

        // 未登录 / 非法参数
        mockMvc.perform(get("/api/v1/me/claims"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/me/claims")
                        .header("Authorization", WU)
                        .param("page", "0"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
        mockMvc.perform(get("/api/v1/me/claims")
                        .header("Authorization", WU)
                        .param("status", "UNKNOWN"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(get("/api/v1/me/claims")
                        .header("Authorization", WU)
                        .param("scope", "all"))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void concurrentApprovalOnlyOneSucceeds() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<String>> futures = new ArrayList<>();
            for (int index = 0; index < 2; index++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await(5, TimeUnit.SECONDS);
                    try {
                        claimService.decideClaim(CHEN, CLAIM1,
                                new ClaimDecisionRequest("APPROVE", "并发批准", 0));
                        return "OK";
                    } catch (BusinessRuleException exception) {
                        return exception.code();
                    }
                }));
            }
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            List<String> results = new ArrayList<>();
            for (Future<String> future : futures) {
                results.add(future.get(10, TimeUnit.SECONDS));
            }
            assertEquals(1, results.stream().filter("OK"::equals).count(), "只能有一个批准成功：" + results);
            assertEquals(1, results.stream()
                    .filter(code -> "VERSION_CONFLICT".equals(code) || "INVALID_STATE_TRANSITION".equals(code))
                    .count(), "另一个请求应因版本冲突或状态迁移失败：" + results);
            assertEquals("APPROVED", dataSource.claimById(CLAIM1).orElseThrow().status());
            assertEquals("RETURNED", dataSource.itemById(ITEM1).orElseThrow().status());
        } finally {
            pool.shutdownNow();
        }
    }
}
