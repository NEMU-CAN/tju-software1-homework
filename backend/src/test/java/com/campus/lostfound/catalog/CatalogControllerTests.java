package com.campus.lostfound.catalog;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class CatalogControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void publicItemsOnlyContainActiveVisibleRecords() throws Exception {
        mockMvc.perform(get("/api/v1/items"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.page.totalElements").value(4))
                .andExpect(jsonPath("$.data.content[0].privateHints").doesNotExist());
    }

    @Test
    void hiddenItemLooksNotFound() throws Exception {
        mockMvc.perform(get("/api/v1/items/10000000-0000-4000-8000-000000000005"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void invalidTimeRangeReturns422() throws Exception {
        mockMvc.perform(get("/api/v1/items")
                        .param("occurredFrom", "2026-12-16T10:00:00Z")
                        .param("occurredTo", "2026-12-15T10:00:00Z"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
    }
}
