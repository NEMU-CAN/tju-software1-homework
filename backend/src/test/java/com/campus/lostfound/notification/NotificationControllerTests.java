package com.campus.lostfound.notification;

import com.campus.lostfound.catalog.domain.CatalogDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class NotificationControllerTests {

    private static final String CHEN = "Bearer mock.demo_chen.token";
    private static final String CHEN_NOTIFICATION = "50000000-0000-4000-8000-000000000001";
    private static final String WU_NOTIFICATION = "50000000-0000-4000-8000-000000000002";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CatalogDataSource dataSource;

    @BeforeEach
    void resetBefore() {
        dataSource.reset();
    }

    @AfterEach
    void resetAfter() {
        dataSource.reset();
    }

    @Test
    void listsOnlyOwnNotificationsWithUnreadCount() throws Exception {
        mockMvc.perform(get("/api/v1/notifications")
                        .header("Authorization", CHEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(1))
                .andExpect(jsonPath("$.data.page.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[0].id").value(CHEN_NOTIFICATION))
                .andExpect(jsonPath("$.data.content[0].isRead").value(false))
                .andExpect(jsonPath("$.data.content[1].isRead").value(true));

        mockMvc.perform(get("/api/v1/notifications")
                        .header("Authorization", CHEN)
                        .param("unreadOnly", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(1))
                .andExpect(jsonPath("$.data.page.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].id").value(CHEN_NOTIFICATION));
    }

    @Test
    void markReadOnlyOwnNotificationAndIsIdempotent() throws Exception {
        // 通知只对接收人本人可见
        mockMvc.perform(patch("/api/v1/notifications/" + WU_NOTIFICATION + "/read")
                        .header("Authorization", CHEN))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"));
        assertFalse(dataSource.notificationById(WU_NOTIFICATION).orElseThrow().isRead());

        mockMvc.perform(patch("/api/v1/notifications/" + CHEN_NOTIFICATION + "/read")
                        .header("Authorization", CHEN))
                .andExpect(status().isNoContent());
        assertTrue(dataSource.notificationById(CHEN_NOTIFICATION).orElseThrow().isRead());

        // 重复标记保持幂等
        mockMvc.perform(patch("/api/v1/notifications/" + CHEN_NOTIFICATION + "/read")
                        .header("Authorization", CHEN))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/notifications")
                        .header("Authorization", CHEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(0))
                .andExpect(jsonPath("$.data.content[0].isRead").value(true));
    }

    @Test
    void notificationEndpointsRequireLoginAndValidateParameters() throws Exception {
        mockMvc.perform(get("/api/v1/notifications"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));

        mockMvc.perform(get("/api/v1/notifications")
                        .header("Authorization", CHEN)
                        .param("page", "0"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));

        mockMvc.perform(patch("/api/v1/notifications/50000000-0000-4000-8000-000000000999/read")
                        .header("Authorization", CHEN))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"));
    }
}
