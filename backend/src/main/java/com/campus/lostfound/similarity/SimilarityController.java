package com.campus.lostfound.similarity;

import com.campus.lostfound.common.api.ApiResponse;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/items")
public class SimilarityController {

    private final SimilarityService service;

    public SimilarityController(SimilarityService service) {
        this.service = service;
    }

    @PostMapping("/{itemId}/similar")
    ApiResponse<SimilarityService.SimilarityResult> similar(
            @PathVariable String itemId,
            @RequestBody(required = false) SimilarityRequest request
    ) {
        int limit = request == null || request.limit() == null ? 5 : request.limit();
        return ApiResponse.ok(service.findSimilar(itemId, limit));
    }

    record SimilarityRequest(Integer limit) {
    }
}
