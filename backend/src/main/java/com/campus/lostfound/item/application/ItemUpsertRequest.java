package com.campus.lostfound.item.application;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ItemUpsertRequest(
        @NotBlank @Pattern(regexp = "LOST|FOUND") String itemType,
        @NotBlank String categoryId,
        @NotBlank @Size(min = 2, max = 80) String title,
        @NotBlank @Size(min = 10, max = 1000) String publicDescription,
        @Size(max = 500) String privateHints,
        @NotBlank String occurredStartAt,
        @NotBlank String occurredEndAt,
        @NotBlank @Size(min = 2, max = 120) String locationText,
        @Size(max = 32) String locationCode,
        @NotBlank @Pattern(regexp = "PLATFORM_ONLY|AFTER_APPROVAL") String contactPolicy,
        @Size(max = 5) List<@NotBlank String> imageIds,
        Number version
) {
    public ItemUpsertRequest {
        title = title == null ? null : title.strip();
        publicDescription = publicDescription == null ? null : publicDescription.strip();
        locationText = locationText == null ? null : locationText.strip();
    }
}
