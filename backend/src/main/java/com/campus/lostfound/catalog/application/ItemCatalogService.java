package com.campus.lostfound.catalog.application;

import com.campus.lostfound.catalog.domain.CatalogDataSource;
import com.campus.lostfound.catalog.domain.CategoryView;
import com.campus.lostfound.catalog.domain.ItemImageSeed;
import com.campus.lostfound.catalog.domain.ItemSeed;
import com.campus.lostfound.catalog.domain.UserSeed;
import com.campus.lostfound.common.api.PageResult;
import com.campus.lostfound.common.exception.BusinessRuleException;
import com.campus.lostfound.common.exception.ResourceNotFoundException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ItemCatalogService {

    private static final List<String> PUBLIC_ACTIVE_STATUSES = List.of("OPEN", "MATCHING");
    private final CatalogDataSource dataSource;

    public ItemCatalogService(CatalogDataSource dataSource) {
        this.dataSource = dataSource;
    }

    public List<CategoryView> categories() {
        return dataSource.categories().stream()
                .filter(CategoryView::enabled)
                .sorted(Comparator.comparingInt(CategoryView::sortOrder))
                .toList();
    }

    public PageResult<ItemSummaryView> publicItems(
            String itemType,
            String categoryId,
            String keyword,
            String locationCode,
            int page,
            int size
    ) {
        return publicItems(itemType, categoryId, keyword, locationCode, null, null, "createdAt,desc", page, size);
    }

    public PageResult<ItemSummaryView> publicItems(
            String itemType,
            String categoryId,
            String keyword,
            String locationCode,
            String occurredFrom,
            String occurredTo,
            String sort,
            int page,
            int size
    ) {
        if (page < 1 || size < 1 || size > 100) {
            throw BusinessRuleException.unprocessable("VALIDATION_ERROR", "分页参数需满足 page>=1 且 1<=size<=100");
        }
        Instant fromInstant = parseOptionalInstant(occurredFrom, "occurredFrom");
        Instant toInstant = parseOptionalInstant(occurredTo, "occurredTo");
        if (fromInstant != null && toInstant != null && fromInstant.isAfter(toInstant)) {
            throw BusinessRuleException.unprocessable("VALIDATION_ERROR", "occurredFrom 不能晚于 occurredTo");
        }

        String normalizedKeyword = normalize(keyword);
        Comparator<ItemSeed> comparator = resolveComparator(sort, normalizedKeyword);

        List<ItemSummaryView> result = dataSource.items().stream()
                .filter(this::isPublicActive)
                .filter(item -> blank(itemType) || item.itemType().equalsIgnoreCase(itemType))
                .filter(item -> blank(categoryId) || item.categoryId().equals(categoryId))
                .filter(item -> blank(locationCode) || locationMatches(item.locationCode(), locationCode))
                .filter(item -> timeIntersects(item, fromInstant, toInstant))
                .filter(item -> normalizedKeyword.isEmpty() || searchableText(item).contains(normalizedKeyword))
                .sorted(comparator)
                .map(this::summary)
                .toList();
        return PageResult.of(result, page, size);
    }

    public ItemDetailView publicItem(String id) {
        ItemSeed item = dataSource.items().stream()
                .filter(candidate -> candidate.id().equals(id))
                .filter(this::isPublicActive)
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("记录不存在或当前不可见"));
        ItemSummaryView summary = summary(item);
        List<ItemImageView> images = dataSource.images().stream()
                .filter(image -> image.itemId().equals(id))
                .sorted(Comparator.comparingInt(ItemImageSeed::sortOrder))
                .map(image -> new ItemImageView(image.id(), image.url(), image.thumbnailUrl()))
                .toList();
        return new ItemDetailView(
                summary.id(), summary.itemType(), summary.category(), summary.title(), summary.publicDescription(),
                summary.occurredStartAt(), summary.occurredEndAt(), summary.locationText(), summary.locationCode(),
                summary.contactPolicy(), summary.status(), summary.visibilityStatus(), summary.owner(),
                summary.coverImageUrl(), summary.createdAt(), summary.updatedAt(), summary.version(), images,
                item.itemType().equals("FOUND"), item.itemType().equals("FOUND") ? null : "只有拾获记录可以发起认领"
        );
    }

    /** 供其他模块（认领、通知、举报等）复用的记录摘要映射。 */
    public ItemSummaryView summaryFor(ItemSeed item) {
        return summary(item);
    }

    private Comparator<ItemSeed> resolveComparator(String sort, String normalizedKeyword) {
        if ("occurredStartAt,desc".equalsIgnoreCase(sort)) {
            return Comparator.comparing(ItemSeed::occurredStartAt).reversed();
        }
        if ("relevance,desc".equalsIgnoreCase(sort) && !normalizedKeyword.isEmpty()) {
            return Comparator.comparingInt((ItemSeed item) -> relevanceScore(item, normalizedKeyword))
                    .reversed()
                    .thenComparing(Comparator.comparing(ItemSeed::createdAt).reversed());
        }
        return Comparator.comparing(ItemSeed::createdAt).reversed();
    }

    private int relevanceScore(ItemSeed item, String normalizedKeyword) {
        int score = 0;
        if (normalize(item.title()).contains(normalizedKeyword)) {
            score += 3;
        }
        if (normalize(item.locationText()).contains(normalizedKeyword)) {
            score += 2;
        }
        if (normalize(item.publicDescription()).contains(normalizedKeyword)) {
            score += 1;
        }
        return score;
    }

    private boolean timeIntersects(ItemSeed item, Instant fromInstant, Instant toInstant) {
        if (fromInstant == null && toInstant == null) {
            return true;
        }
        Instant start = parseItemInstant(item.occurredStartAt());
        Instant end = parseItemInstant(item.occurredEndAt());
        if (start == null || end == null) {
            return true;
        }
        if (fromInstant != null && end.isBefore(fromInstant)) {
            return false;
        }
        return toInstant == null || !start.isAfter(toInstant);
    }

    private Instant parseOptionalInstant(String raw, String fieldName) {
        if (blank(raw)) {
            return null;
        }
        try {
            return Instant.parse(raw.trim());
        } catch (DateTimeParseException exception) {
            throw BusinessRuleException.unprocessable("VALIDATION_ERROR", fieldName + " 需为 ISO 8601 UTC 时间格式");
        }
    }

    private Instant parseItemInstant(String raw) {
        if (blank(raw)) {
            return null;
        }
        try {
            return Instant.parse(raw);
        } catch (DateTimeParseException exception) {
            return null;
        }
    }

    private ItemSummaryView summary(ItemSeed item) {
        Map<String, CategoryView> categories = dataSource.categories().stream()
                .collect(Collectors.toMap(CategoryView::id, Function.identity()));
        CategoryView category = categories.get(item.categoryId());
        UserSeed owner = dataSource.userById(item.ownerId())
                .orElseThrow(() -> new IllegalStateException("数据源中的发布者不存在：" + item.ownerId()));
        String cover = dataSource.images().stream()
                .filter(image -> image.itemId().equals(item.id()))
                .min(Comparator.comparingInt(ItemImageSeed::sortOrder))
                .map(ItemImageSeed::thumbnailUrl)
                .orElse(null);
        return new ItemSummaryView(
                item.id(), item.itemType(), category, item.title(), item.publicDescription(),
                item.occurredStartAt(), item.occurredEndAt(), item.locationText(), item.locationCode(),
                item.contactPolicy(), item.status(), item.visibilityStatus(),
                new UserSummary(owner.id(), owner.displayName(), owner.avatarUrl()), cover,
                item.createdAt(), item.updatedAt(), item.version()
        );
    }

    private boolean isPublicActive(ItemSeed item) {
        return "PUBLIC".equals(item.visibilityStatus()) && PUBLIC_ACTIVE_STATUSES.contains(item.status());
    }

    private boolean locationMatches(String actual, String expected) {
        return actual != null && actual.equalsIgnoreCase(expected);
    }

    private String searchableText(ItemSeed item) {
        return normalize(item.title() + " " + item.publicDescription() + " " + item.locationText());
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
