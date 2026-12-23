package com.campus.lostfound.claim.web;

import com.campus.lostfound.claim.application.ClaimDecisionRequest;
import com.campus.lostfound.claim.application.ClaimDetailView;
import com.campus.lostfound.claim.application.ClaimService;
import com.campus.lostfound.claim.application.ClaimSupplementRequest;
import com.campus.lostfound.claim.application.ClaimWithdrawRequest;
import com.campus.lostfound.claim.application.CreateClaimRequest;
import com.campus.lostfound.common.api.ApiResponse;
import com.campus.lostfound.common.api.PageResult;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class ClaimController {

    private final ClaimService claimService;

    public ClaimController(ClaimService claimService) {
        this.claimService = claimService;
    }

    @PostMapping("/items/{itemId}/claims")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<ClaimDetailView> createClaim(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable String itemId,
            @RequestBody CreateClaimRequest request
    ) {
        return ApiResponse.ok(claimService.createClaim(authorization, itemId, request));
    }

    @GetMapping("/items/{itemId}/claims")
    ApiResponse<PageResult<ClaimDetailView>> listClaimsForItem(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable String itemId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.ok(claimService.listClaimsForItem(authorization, itemId, page, size));
    }

    @GetMapping("/me/claims")
    ApiResponse<PageResult<ClaimDetailView>> listMyClaims(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String scope,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.ok(claimService.listMyClaims(authorization, status, scope, page, size));
    }

    @PatchMapping("/claims/{claimId}/decision")
    ApiResponse<ClaimDetailView> decideClaim(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable String claimId,
            @RequestBody ClaimDecisionRequest request
    ) {
        return ApiResponse.ok(claimService.decideClaim(authorization, claimId, request));
    }

    @PostMapping("/claims/{claimId}/supplement")
    ApiResponse<ClaimDetailView> supplementClaim(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable String claimId,
            @RequestBody ClaimSupplementRequest request
    ) {
        return ApiResponse.ok(claimService.supplementClaim(authorization, claimId, request));
    }

    @PostMapping("/claims/{claimId}/withdraw")
    ApiResponse<ClaimDetailView> withdrawClaim(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable String claimId,
            @RequestBody ClaimWithdrawRequest request
    ) {
        return ApiResponse.ok(claimService.withdrawClaim(authorization, claimId, request));
    }
}
