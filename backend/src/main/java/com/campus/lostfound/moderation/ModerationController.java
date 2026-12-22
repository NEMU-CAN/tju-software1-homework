package com.campus.lostfound.moderation;

import com.campus.lostfound.auth.security.AuthGuard;
import com.campus.lostfound.catalog.domain.UserSeed;
import com.campus.lostfound.common.api.ApiResponse;
import com.campus.lostfound.common.api.PageResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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
public class ModerationController {

    private final ModerationService service;
    private final AuthGuard authGuard;

    public ModerationController(ModerationService service, AuthGuard authGuard) {
        this.service = service;
        this.authGuard = authGuard;
    }

    @GetMapping("/admin/items/review-queue")
    ApiResponse<PageResult<ModerationService.OwnedItemDetailView>> reviewQueue(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        authGuard.requireAdmin(authorization);
        return ApiResponse.ok(service.reviewQueue(page, size));
    }

    @PatchMapping("/admin/items/{itemId}/review")
    ApiResponse<ModerationService.OwnedItemDetailView> reviewItem(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable String itemId,
            @Valid @RequestBody ReviewRequest request
    ) {
        UserSeed admin = authGuard.requireAdmin(authorization);
        return ApiResponse.ok(service.reviewItem(itemId, request.action(), request.reviewNote(), request.version(), admin));
    }

    @PatchMapping("/admin/items/{itemId}/visibility")
    ApiResponse<ModerationService.OwnedItemDetailView> visibility(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable String itemId,
            @Valid @RequestBody VisibilityRequest request
    ) {
        UserSeed admin = authGuard.requireAdmin(authorization);
        return ApiResponse.ok(service.changeVisibility(itemId, request.visibilityStatus(), request.reason(),
                request.version(), admin));
    }

    @PostMapping("/items/{itemId}/reports")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<ModerationService.ReportDetailView> createReport(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable String itemId,
            @Valid @RequestBody ReportCreateRequest request
    ) {
        UserSeed reporter = authGuard.requireUser(authorization);
        return ApiResponse.ok(service.createReport(itemId, request.reasonCode(), request.description(), reporter));
    }

    @GetMapping("/admin/reports")
    ApiResponse<PageResult<ModerationService.ReportDetailView>> reports(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        authGuard.requireAdmin(authorization);
        return ApiResponse.ok(service.reports(status, page, size));
    }

    @PatchMapping("/admin/reports/{reportId}/resolution")
    ApiResponse<ModerationService.ReportDetailView> resolveReport(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable String reportId,
            @Valid @RequestBody ReportResolutionRequest request
    ) {
        UserSeed admin = authGuard.requireAdmin(authorization);
        return ApiResponse.ok(service.resolveReport(reportId, request.status(), request.action(),
                request.resolutionNote(), admin));
    }

    @GetMapping("/admin/audit-logs")
    ApiResponse<PageResult<ModerationService.AuditLogView>> auditLogs(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        authGuard.requireAdmin(authorization);
        return ApiResponse.ok(service.auditLogs(page, size));
    }

    record ReviewRequest(@NotBlank String action, String reviewNote, @NotNull @Min(0) Integer version) {
    }

    record VisibilityRequest(
            @NotBlank String visibilityStatus,
            @NotBlank String reason,
            @NotNull @Min(0) Integer version
    ) {
    }

    record ReportCreateRequest(@NotBlank String reasonCode, @NotBlank String description) {
    }

    record ReportResolutionRequest(
            @NotBlank String status,
            @NotBlank String action,
            @NotBlank String resolutionNote
    ) {
    }
}
