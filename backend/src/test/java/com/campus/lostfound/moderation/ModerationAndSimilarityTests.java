package com.campus.lostfound.moderation;

import com.campus.lostfound.catalog.domain.CatalogDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ModerationAndSimilarityTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CatalogDataSource dataSource;

    @BeforeEach
    void resetData() {
        dataSource.reset();
    }

    @Test
    void normalUserCannotCallAdminEndpoints() throws Exception {
        mockMvc.perform(get("/api/v1/admin/items/review-queue")
                        .header("Authorization", "Bearer mock.demo_chen.token"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    @Test
    void reviewAndVisibilityChangesAreAuditedAndHiddenItemBecomesInvisible() throws Exception {
        mockMvc.perform(patch("/api/v1/admin/items/10000000-0000-4000-8000-000000000003/review")
                        .header("Authorization", "Bearer mock.admin_demo.token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"action":"APPROVE","version":0}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("OPEN"))
                .andExpect(jsonPath("$.data.privateHints").exists());

        mockMvc.perform(patch("/api/v1/admin/items/10000000-0000-4000-8000-000000000003/visibility")
                        .header("Authorization", "Bearer mock.admin_demo.token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"visibilityStatus":"HIDDEN","reason":"包含需进一步确认的信息","version":1}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.visibilityStatus").value("HIDDEN"));

        mockMvc.perform(get("/api/v1/items/10000000-0000-4000-8000-000000000003"))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/admin/audit-logs")
                        .header("Authorization", "Bearer mock.admin_demo.token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].action").value("ITEM_VISIBILITY_HIDE"));
    }

    @Test
    void reportRejectsDuplicatePendingSubmission() throws Exception {
        String request = """
                {"reasonCode":"OTHER","description":"地点描述疑似有误，请管理员进一步核实记录。"}
                """;
        mockMvc.perform(post("/api/v1/items/10000000-0000-4000-8000-000000000007/reports")
                        .header("Authorization", "Bearer mock.demo_chen.token")
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/items/10000000-0000-4000-8000-000000000007/reports")
                        .header("Authorization", "Bearer mock.demo_chen.token")
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("DUPLICATE_PENDING_REPORT"));
    }

    @Test
    void similarityReturnsOnlyOppositePublicTypeAndNeverLeaksPrivateFields() throws Exception {
        mockMvc.perform(post("/api/v1/items/10000000-0000-4000-8000-000000000007/similar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"limit\":10}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.mode").value("LOCAL_BASELINE"))
                .andExpect(jsonPath("$.data.degraded").value(true))
                .andExpect(jsonPath("$.data.candidates[*].item.itemType", everyItem(org.hamcrest.Matchers.is("FOUND"))))
                .andExpect(jsonPath("$.data.candidates[*].item.visibilityStatus", everyItem(org.hamcrest.Matchers.is("PUBLIC"))))
                .andExpect(content().string(not(org.hamcrest.Matchers.containsString("privateHints"))))
                .andExpect(content().string(not(org.hamcrest.Matchers.containsString("proofNote"))));
    }
}
