package com.campus.lostfound.item.web;

import com.campus.lostfound.common.api.ApiResponse;
import com.campus.lostfound.common.api.PageResult;
import com.campus.lostfound.item.application.ItemService;
import com.campus.lostfound.item.application.ItemUpsertRequest;
import com.campus.lostfound.item.application.OwnedItemDetail;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class ItemController {
    private final ItemService service;

    public ItemController(ItemService service) {
        this.service = service;
    }

    @PostMapping("/items")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<OwnedItemDetail> createItem(
            @RequestHeader(value = "Authorization", required = false) String auth,
            @Valid @RequestBody ItemUpsertRequest body) {
        return ApiResponse.ok(service.create(auth, body));
    }

    @GetMapping("/me/items")
    public ApiResponse<PageResult<OwnedItemDetail>> listMyItems(
            @RequestHeader(value = "Authorization", required = false) String auth,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(service.mine(auth, status, page, size));
    }

    @PatchMapping("/items/{itemId}")
    public ApiResponse<OwnedItemDetail> updateItem(
            @RequestHeader(value = "Authorization", required = false) String auth,
            @PathVariable String itemId, @Valid @RequestBody ItemUpsertRequest body) {
        return ApiResponse.ok(service.update(auth, itemId, body));
    }

    @PostMapping("/items/{itemId}/close")
    public ApiResponse<OwnedItemDetail> closeItem(
            @RequestHeader(value = "Authorization", required = false) String auth,
            @PathVariable String itemId, @Valid @RequestBody CloseRequest body) {
        return ApiResponse.ok(service.close(auth, itemId, body.reason(), body.version()));
    }

    public record CloseRequest(@NotBlank @Size(min = 2, max = 300) String reason, Number version) {
        public CloseRequest {
            reason = reason == null ? null : reason.strip();
        }
    }
}
