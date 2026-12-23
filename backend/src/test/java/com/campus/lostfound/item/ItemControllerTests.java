package com.campus.lostfound.item;

import com.campus.lostfound.catalog.domain.CatalogDataSource;
import com.campus.lostfound.catalog.domain.ItemSeed;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Separate Spring context: always read the demo seed, never load or flush a runtime snapshot.
@SpringBootTest(properties = {"app.runtime-data-path=", "app.mock-data-path=../mock/db.json",
        "app.auth.allow-mock-tokens=true"})
@AutoConfigureMockMvc
@Execution(ExecutionMode.SAME_THREAD)
class ItemControllerTests {
    private static final String ITEMS = "/api/v1/items";
    private static final String MINE = "/api/v1/me/items";
    private static final String CHEN = "Bearer mock.demo_chen.token";
    private static final String ZHOU = "Bearer mock.demo_zhou.token";
    private static final String LIN = "Bearer mock.demo_lin.token";
    private static final String WU = "Bearer mock.demo_wu.token";
    private static final String ADMIN = "Bearer mock.admin_demo.token";
    private static final String CHEN_ID = "22222222-2222-4222-8222-222222222222";
    private static final String CATEGORY = "aaaaaaaa-0001-4000-8000-000000000001";
    private static final String MATCHING = "10000000-0000-4000-8000-000000000001";
    private static final String REJECTED = "10000000-0000-4000-8000-000000000004";
    private static final String HIDDEN = "10000000-0000-4000-8000-000000000005";
    private static final String RETURNED = "10000000-0000-4000-8000-000000000006";
    private static final String UNKNOWN = "10000000-0000-4000-8000-000000000099";
    private static final String HINT = "WP2-仅本人可见的卡套编号";

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private CatalogDataSource db;

    @BeforeEach
    void reset() {
        db.reset();
    }

    private static Map<String, Object> form() {
        return new HashMap<>(Map.of(
                "itemType", "FOUND", "categoryId", CATEGORY, "title", "WP2蓝色校园卡套",
                "publicDescription", "第三教学楼门口发现一个蓝色校园卡套。", "privateHints", HINT,
                "occurredStartAt", "2026-12-15T09:00:00Z", "occurredEndAt", "2026-12-15T10:00:00Z",
                "locationText", "第三教学楼门口", "locationCode", "TEACHING_3", "contactPolicy", "PLATFORM_ONLY"));
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Object body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(body));
    }

    private MockHttpServletRequestBuilder edit(String id, int version) {
        var body = form();
        body.put("version", version);
        return json(patch(ITEMS + "/" + id), body);
    }

    private MockHttpServletRequestBuilder close(String id, int version, String reason) {
        return json(post(ITEMS + "/" + id + "/close"), Map.of("reason", reason, "version", version));
    }

    private JsonNode success(MockHttpServletRequestBuilder request, String auth, int expected) throws Exception {
        if (auth != null) request.header("Authorization", auth);
        var response = mvc.perform(request).andExpect(status().is(expected))
                .andExpect(jsonPath("$.success").value(true)).andExpect(jsonPath("$.data").exists())
                .andReturn().getResponse();
        return mapper.readTree(response.getContentAsByteArray()).path("data");
    }

    private JsonNode mine(String auth, String status) throws Exception {
        return success(get(MINE).param("status", status), auth, 200).path("content");
    }

    private void failure(MockHttpServletRequestBuilder request, String auth, int expected, String code) throws Exception {
        var items = db.items();
        var claims = db.claims();
        var audits = db.auditLogs();
        var notifications = db.notifications();
        if (auth != null) request.header("Authorization", auth);
        var response = mvc.perform(request).andExpect(status().is(expected))
                .andExpect(jsonPath("$.success").value(false)).andExpect(jsonPath("$.error.code").value(code))
                .andExpect(jsonPath("$.error.requestId").isNotEmpty()).andExpect(jsonPath("$.data").doesNotExist())
                .andReturn().getResponse();
        assertFalse(mapper.readTree(response.getContentAsByteArray()).toString().contains(HINT));
        assertEquals(items, db.items());
        assertEquals(claims, db.claims());
        assertEquals(audits, db.auditLogs());
        assertEquals(notifications, db.notifications());
    }

    private ItemSeed item(String id) {
        return db.itemById(id).orElseThrow();
    }

    @ParameterizedTest
    @ValueSource(strings = {"LOST", "FOUND"})
    void createBindsOwnerAndLifecycleOnServerAndKeepsPendingPrivate(String type) throws Exception {
        var body = form();
        body.put("itemType", type);
        body.put("ownerId", item(REJECTED).ownerId());
        body.put("status", "OPEN");
        body.put("visibilityStatus", "HIDDEN");
        body.put("version", 88);
        body.put("reviewNote", "假审核意见");
        body.put("closedReason", "假关闭原因");
        int count = db.items().size();
        var created = success(json(post(ITEMS), body), CHEN, 201);
        String id = created.path("id").asText();
        UUID.fromString(id);
        assertEquals(count + 1, db.items().size());
        assertEquals(CHEN_ID, created.at("/owner/id").asText());
        assertEquals(CHEN_ID, item(id).ownerId());
        assertEquals(CATEGORY, created.at("/category/id").asText());
        assertEquals(type, created.path("itemType").asText());
        assertEquals("PENDING_REVIEW", created.path("status").asText());
        assertEquals("PUBLIC", created.path("visibilityStatus").asText());
        assertEquals(0, created.path("version").asInt(-1));
        assertNull(item(id).reviewNote());
        assertNull(item(id).closedReason());
        assertEquals(HINT, created.path("privateHints").asText());
        var own = mine(CHEN, "PENDING_REVIEW");
        assertEquals(1, own.size());
        assertEquals(id, own.at("/0/id").asText());
        assertEquals(HINT, own.at("/0/privateHints").asText());
        assertFalse(own.toString().contains("demo_chen"));
        assertEquals(0, mine(ZHOU, "PENDING_REVIEW").size());
        assertEquals(0, mine(ADMIN, "PENDING_REVIEW").size());
        failure(get(ITEMS + "/" + id), null, 404, "RESOURCE_NOT_FOUND");
        assertEquals(0, success(get(ITEMS).param("keyword", "WP2"), null, 200).path("content").size());
    }

    @Test
    void acceptsInclusiveLimitsEqualTimesAndOmittedOptionals() throws Exception {
        var body = form();
        body.put("title", "卡套");
        body.put("publicDescription", "蓝".repeat(10));
        body.put("locationText", "三教");
        body.put("occurredEndAt", body.get("occurredStartAt"));
        body.remove("privateHints");
        body.remove("locationCode");
        var created = success(json(post(ITEMS), body), CHEN, 201);
        String id = created.path("id").asText();
        assertNull(item(id).privateHints());
        body.put("version", 0);
        body.put("title", "卡".repeat(80));
        body.put("publicDescription", "蓝".repeat(1000));
        body.put("locationText", "楼".repeat(120));
        body.put("locationCode", "A".repeat(32));
        body.put("privateHints", "字".repeat(500));
        body.put("contactPolicy", "AFTER_APPROVAL");
        var updated = success(json(patch(ITEMS + "/" + id), body), CHEN, 200);
        for (String key : new String[]{"title", "publicDescription", "locationText", "locationCode", "privateHints", "contactPolicy"}) {
            assertEquals(body.get(key), updated.path(key).asText(), key);
        }
        assertEquals("PENDING_REVIEW", updated.path("status").asText());
        assertEquals(1, updated.path("version").asInt());
    }

    static Stream<Arguments> invalidFields() {
        return Stream.of(Arguments.of("itemType", "OTHER"), Arguments.of("categoryId", UNKNOWN),
                Arguments.of("title", "卡"), Arguments.of("title", "   "), Arguments.of("title", "卡".repeat(81)),
                Arguments.of("publicDescription", "蓝".repeat(9)), Arguments.of("publicDescription", "蓝".repeat(1001)),
                Arguments.of("privateHints", "字".repeat(501)), Arguments.of("locationText", "楼"),
                Arguments.of("locationText", "楼".repeat(121)), Arguments.of("locationCode", "A".repeat(33)),
                Arguments.of("occurredEndAt", "2026-12-15T08:59:59Z"), Arguments.of("contactPolicy", "PUBLIC"),
                Arguments.of("imageIds", Collections.nCopies(6, UNKNOWN)));
    }

    @ParameterizedTest(name = "invalid field {index}: {0}")
    @MethodSource("invalidFields")
    void invalidValuesFailBothCreateAndEdit(String field, Object value) throws Exception {
        var body = form();
        body.put(field, value);
        failure(json(post(ITEMS), body), CHEN, 422, "VALIDATION_ERROR");
        body.put("version", 2);
        failure(json(patch(ITEMS + "/" + HIDDEN), body), CHEN, 422, "VALIDATION_ERROR");
    }

    @ParameterizedTest
    @ValueSource(strings = {"itemType", "categoryId", "title", "publicDescription", "occurredStartAt",
            "occurredEndAt", "locationText", "contactPolicy"})
    void createAndFullEditRequireEveryMandatoryField(String field) throws Exception {
        var body = form();
        body.remove(field);
        failure(json(post(ITEMS), body), CHEN, 422, "VALIDATION_ERROR");
        body.put("version", 2);
        failure(json(patch(ITEMS + "/" + HIDDEN), body), CHEN, 422, "VALIDATION_ERROR");
    }

    @Test
    void writeRequiresVersionAndCloseRequiresBoundedReason() throws Exception {
        failure(json(patch(ITEMS + "/" + MATCHING), form()), CHEN, 422, "VALIDATION_ERROR");
        failure(edit(MATCHING, -1), CHEN, 422, "VALIDATION_ERROR");
        String url = ITEMS + "/" + MATCHING + "/close";
        failure(json(post(url), Map.of("reason", "已找回")), CHEN, 422, "VALIDATION_ERROR");
        failure(json(post(url), Map.of("version", 2)), CHEN, 422, "VALIDATION_ERROR");
        failure(close(MATCHING, -1, "已找回"), CHEN, 422, "VALIDATION_ERROR");
        for (String reason : new String[]{"短", "   ", "长".repeat(301)}) {
            failure(close(MATCHING, 2, reason), CHEN, 422, "VALIDATION_ERROR");
        }
    }

    @Test
    void allEndpointsRequireAuthenticationAndWritesCheckOwnership() throws Exception {
        failure(json(post(ITEMS), form()), null, 401, "UNAUTHORIZED");
        failure(get(MINE), null, 401, "UNAUTHORIZED");
        failure(edit(MATCHING, 2), null, 401, "UNAUTHORIZED");
        failure(close(MATCHING, 2, "结束"), null, 401, "UNAUTHORIZED");
        failure(edit(MATCHING, 2), ZHOU, 403, "FORBIDDEN");
        failure(close(MATCHING, 2, "结束"), ZHOU, 403, "FORBIDDEN");
        failure(edit(UNKNOWN, 0), CHEN, 404, "RESOURCE_NOT_FOUND");
        failure(close(UNKNOWN, 0, "结束"), CHEN, 404, "RESOURCE_NOT_FOUND");
    }

    @Test
    void minePaginatesOnlyOwnedItemsAndFiltersBeforePaging() throws Exception {
        var page = success(get(MINE), CHEN, 200);
        assertEquals(1, page.at("/page/number").asInt());
        assertEquals(20, page.at("/page/size").asInt());
        assertEquals(2, page.at("/page/totalElements").asInt());
        for (var row : page.path("content")) assertEquals(CHEN_ID, row.at("/owner/id").asText());
        var first = success(get(MINE).param("size", "1"), CHEN, 200);
        var second = success(get(MINE).param("size", "1").param("page", "2"), CHEN, 200);
        assertEquals(2, second.at("/page/number").asInt());
        assertEquals(2, second.at("/page/totalPages").asInt());
        assertEquals(1, second.path("content").size());
        assertNotEquals(first.at("/content/0/id"), second.at("/content/0/id"));
        var hidden = success(get(MINE).param("status", "OPEN").param("size", "100"), CHEN, 200);
        assertEquals(1, hidden.at("/page/totalElements").asInt());
        assertEquals(HIDDEN, hidden.at("/content/0/id").asText());
        assertEquals("HIDDEN", hidden.at("/content/0/visibilityStatus").asText());
        assertEquals(item(HIDDEN).privateHints(), hidden.at("/content/0/privateHints").asText());
        assertEquals(0, success(get(MINE).param("page", "3").param("size", "1"), CHEN, 200).path("content").size());
    }

    @Test
    void badRequestsAreDistinctFromBusinessValidationErrors() throws Exception {
        failure(post(ITEMS).contentType(MediaType.APPLICATION_JSON).content("{"), CHEN, 400, "BAD_REQUEST");
        failure(get(MINE).param("page", "abc"), CHEN, 400, "BAD_REQUEST");
        failure(get(MINE).param("page", "0"), CHEN, 422, "VALIDATION_ERROR");
        failure(get(MINE).param("size", "0"), CHEN, 422, "VALIDATION_ERROR");
        failure(get(MINE).param("size", "101"), CHEN, 422, "VALIDATION_ERROR");
        failure(get(MINE).param("status", "UNKNOWN"), CHEN, 422, "VALIDATION_ERROR");
    }

    @Test
    void ownerResubmitsRejectedItemWithoutOldReviewAndCannotReplayVersion() throws Exception {
        var original = item(REJECTED);
        var rejected = mine(WU, "REJECTED");
        assertEquals(original.reviewNote(), rejected.at("/0/reviewNote").asText());
        var logs = db.auditLogs();
        var body = form();
        body.put("itemType", "LOST");
        body.put("version", original.version());
        body.put("status", "OPEN");
        body.put("ownerId", CHEN_ID);
        var updated = success(json(patch(ITEMS + "/" + REJECTED), body), WU, 200);
        assertEquals("PENDING_REVIEW", updated.path("status").asText());
        assertEquals(original.version() + 1, updated.path("version").asInt());
        var stored = item(REJECTED);
        assertEquals(original.ownerId(), stored.ownerId());
        assertEquals(original.createdAt(), stored.createdAt());
        assertEquals(body.get("title"), stored.title());
        assertNull(stored.reviewedAt());
        assertTrue(db.auditLogs().containsAll(logs));
        assertEquals(0, mine(WU, "REJECTED").size());
        assertEquals(REJECTED, mine(WU, "PENDING_REVIEW").at("/0/id").asText());
        body.put("title", "过期版本写入");
        failure(json(patch(ITEMS + "/" + REJECTED), body), WU, 409, "VERSION_CONFLICT");
        failure(close(REJECTED, original.version(), "结束"), WU, 409, "VERSION_CONFLICT");
    }

    @Test
    void adminCanMaintainHiddenRecordButCannotTransferOrUnhideItByEditing() throws Exception {
        var body = form();
        body.put("version", 2);
        body.put("ownerId", item(REJECTED).ownerId());
        body.put("visibilityStatus", "PUBLIC");
        body.put("status", "RETURNED");
        var updated = success(json(patch(ITEMS + "/" + HIDDEN), body), ADMIN, 200);
        assertEquals(CHEN_ID, updated.at("/owner/id").asText());
        assertEquals("HIDDEN", updated.path("visibilityStatus").asText());
        assertEquals("OPEN", updated.path("status").asText());
        assertEquals(3, updated.path("version").asInt());
        failure(get(ITEMS + "/" + HIDDEN), null, 404, "RESOURCE_NOT_FOUND");
        String reason = "长".repeat(300);
        var closed = success(close(HIDDEN, 3, reason), ADMIN, 200);
        assertEquals("CLOSED", closed.path("status").asText());
        assertEquals(reason, mine(CHEN, "CLOSED").at("/0/closedReason").asText());
    }

    @Test
    void publicListDetailAndKeywordSearchNeverExposePrivateDataAfterEdit() throws Exception {
        var updated = success(edit(MATCHING, 2), CHEN, 200);
        assertEquals("MATCHING", updated.path("status").asText());
        assertEquals(HINT, updated.path("privateHints").asText());
        var detail = success(get(ITEMS + "/" + MATCHING), null, 200);
        var results = success(get(ITEMS).param("keyword", "WP2蓝色"), null, 200);
        assertEquals(MATCHING, results.at("/content/0/id").asText());
        assertEquals(form().get("title"), detail.path("title").asText());
        for (var response : new JsonNode[]{detail, results}) {
            String text = response.toString();
            for (String forbidden : new String[]{HINT, "privateHints", "proofNote", "reviewNote", "reviewedBy",
                    "closedReason", "passwordHash", "account", "demo_chen"}) {
                assertFalse(text.contains(forbidden), forbidden);
            }
        }
        var privateSearch = success(get(ITEMS).param("keyword", HINT), null, 200);
        assertEquals(0, privateSearch.path("content").size());
    }

    @Test
    void closeEndsBothActiveClaimStatesAndRecordsOnlySanitizedAudit() throws Exception {
        var original = item(MATCHING);
        var claims = db.claims();
        var logs = db.auditLogs();
        assertEquals(2, mine(CHEN, "MATCHING").at("/0/activeClaimCount").asInt());
        failure(close(MATCHING, 1, "过期"), CHEN, 409, "VERSION_CONFLICT");
        var closed = success(close(MATCHING, 2, "找回"), CHEN, 200);
        assertEquals("CLOSED", closed.path("status").asText());
        assertEquals("找回", closed.path("closedReason").asText());
        assertEquals(3, closed.path("version").asInt());
        assertEquals(0, closed.path("activeClaimCount").asInt(-1));
        assertEquals("找回", item(MATCHING).closedReason());
        assertEquals(claims.size(), db.claims().size());
        for (var before : claims) {
            var after = db.claimById(before.id()).orElseThrow();
            if (MATCHING.equals(before.itemId())) {
                assertEquals("REJECTED", after.status());
                assertEquals(before.version() + 1, after.version());
                assertEquals(before.proofNote(), after.proofNote());
            } else {
                assertEquals(before, after);
            }
        }
        var added = db.auditLogs().stream().filter(log -> !logs.contains(log)).toList();
        assertTrue(added.stream().anyMatch(log -> CHEN_ID.equals(log.actorId()) && MATCHING.equals(log.targetId())));
        String audit = mapper.writeValueAsString(added);
        assertFalse(audit.contains(original.privateHints()));
        for (var claim : claims) assertFalse(audit.contains(claim.proofNote()));
        failure(get(ITEMS + "/" + MATCHING), null, 404, "RESOURCE_NOT_FOUND");
        failure(edit(MATCHING, 3), CHEN, 409, "INVALID_STATE_TRANSITION");
        failure(close(MATCHING, 3, "重关"), CHEN, 409, "INVALID_STATE_TRANSITION");
    }

    @Test
    void pendingOwnerCanCloseBeforeReviewWithoutTouchingClaims() throws Exception {
        var body = form();
        body.put("privateHints", null);
        body.put("locationCode", null);
        var created = success(json(post(ITEMS), body), CHEN, 201);
        String id = created.path("id").asText();
        var claims = db.claims();
        var closed = success(close(id, 0, "已自行找回"), CHEN, 200);
        assertEquals("CLOSED", closed.path("status").asText());
        assertEquals(1, closed.path("version").asInt());
        assertEquals(claims, db.claims());
        assertEquals(0, mine(CHEN, "PENDING_REVIEW").size());
        assertEquals(id, mine(CHEN, "CLOSED").at("/0/id").asText());
    }

    @Test
    void returnedRecordIsTerminalEvenForAdmin() throws Exception {
        for (String auth : new String[]{LIN, ADMIN}) {
            failure(edit(RETURNED, 3), auth, 409, "INVALID_STATE_TRANSITION");
            failure(close(RETURNED, 3, "结束"), auth, 409, "INVALID_STATE_TRANSITION");
        }
    }
}
