package com.campus.lostfound.catalog.web;

import com.campus.lostfound.catalog.application.ItemCatalogService;
import com.campus.lostfound.catalog.application.ItemDetailView;
import com.campus.lostfound.catalog.application.ItemSummaryView;
import com.campus.lostfound.catalog.domain.CategoryView;
import com.campus.lostfound.common.api.ApiResponse;
import com.campus.lostfound.common.api.PageResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class CatalogController {

    private final ItemCatalogService service;

    public CatalogController(ItemCatalogService service) {
        this.service = service;
    }

    @GetMapping("/categories")
    ApiResponse<List<CategoryView>> categories() {
        return ApiResponse.ok(service.categories());
    }

    @GetMapping("/items")
    ApiResponse<PageResult<ItemSummaryView>> items(
            @RequestParam(required = false) String itemType,
            @RequestParam(required = false) String categoryId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String locationCode,
            @RequestParam(required = false) String occurredFrom,
            @RequestParam(required = false) String occurredTo,
            @RequestParam(defaultValue = "createdAt,desc") String sort,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.ok(service.publicItems(
                itemType, categoryId, keyword, locationCode, occurredFrom, occurredTo, sort, page, size
        ));
    }

    @GetMapping("/items/{itemId}")
    ApiResponse<ItemDetailView> item(@PathVariable String itemId) {
        return ApiResponse.ok(service.publicItem(itemId));
    }
}
