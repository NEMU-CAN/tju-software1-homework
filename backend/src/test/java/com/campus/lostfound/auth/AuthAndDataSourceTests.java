package com.campus.lostfound.auth;

import com.campus.lostfound.auth.security.AuthGuard;
import com.campus.lostfound.catalog.domain.CatalogDataSource;
import com.campus.lostfound.catalog.domain.ItemSeed;
import com.campus.lostfound.common.exception.ForbiddenException;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AuthAndDataSourceTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AuthGuard authGuard;

    @Autowired
    private CatalogDataSource dataSource;

    @BeforeEach
    void resetData() {
        dataSource.reset();
    }

    @Test
    void loginIssuesSignedTokenAndLogoutRevokesIt() throws Exception {
        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"account":"demo_chen","password":"Demo123!"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.user.account").value("demo_chen"))
                .andReturn();

        JsonNode root = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String token = root.path("data").path("accessToken").asText();
        assertTrue(token.startsWith("lf."));

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.displayName").value("陈同学"));

        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void invalidCredentialsAndForgedTokenReturn401() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"account":"demo_chen","password":"WrongPassword"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer lf.forgedPayload.forgedSignature"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void authGuardEnforcesAdminAndResourceOwnership() {
        assertThrows(ForbiddenException.class,
                () -> authGuard.requireAdmin("Bearer mock.demo_chen.token"));

        var admin = authGuard.requireAdmin("Bearer mock.admin_demo.token");
        assertEquals("ADMIN", admin.role());

        var normalUser = authGuard.requireUser("Bearer mock.demo_chen.token");
        assertThrows(ForbiddenException.class,
                () -> authGuard.requireOwnerOrAdmin(normalUser, "other-user-id"));
    }

    @Test
    void dataSourceSupportsMutableOperationsAndReset() {
        int originalCount = dataSource.items().size();
        ItemSeed sample = dataSource.items().getFirst();
        ItemSeed created = new ItemSeed(
                "10000000-0000-4000-8000-000000000099",
                sample.ownerId(),
                "LOST",
                sample.categoryId(),
                "测试新增校园卡记录",
                "在三教二楼遗失校园卡一张，卡套为蓝色。",
                "背面贴有小型银色贴纸",
                sample.occurredStartAt(),
                sample.occurredEndAt(),
                "第三教学楼二楼",
                "TEACHING_3",
                "PLATFORM_ONLY",
                "PENDING_REVIEW",
                "PUBLIC",
                null,
                null,
                null,
                null,
                0,
                sample.createdAt(),
                sample.updatedAt()
        );
        dataSource.saveItem(created);
        assertEquals(originalCount + 1, dataSource.items().size());
        assertTrue(dataSource.claims().size() >= 4);
        assertTrue(dataSource.reports().size() >= 2);
        assertTrue(dataSource.notifications().size() >= 5);
        assertTrue(dataSource.auditLogs().size() >= 2);

        dataSource.reset();
        assertEquals(originalCount, dataSource.items().size());
    }
}
