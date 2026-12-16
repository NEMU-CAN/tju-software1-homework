package com.campus.lostfound.catalog.application;

import com.campus.lostfound.catalog.domain.CatalogDataSource;
import com.campus.lostfound.catalog.domain.CategoryView;
import com.campus.lostfound.catalog.domain.ItemImageSeed;
import com.campus.lostfound.catalog.domain.ItemSeed;
import com.campus.lostfound.catalog.domain.UserSeed;
import com.campus.lostfound.common.api.PageResult;
import com.campus.lostfound.common.exception.ResourceNotFoundException;
import org.springframework.stereotype.Service;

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
        String normalizedKeyword = normalize(keyword);
        List<ItemSummaryView> result = dataSource.items().stream()
                .filter(this::isPublicActive)
                .filter(item -> blank(itemType) || item.itemType().equalsIgnoreCase(itemType))
                .filter(item -> blank(categoryId) || item.categoryId().equals(categoryId))
                .filter(item -> blank(locationCode) || locationMatches(item.locationCode(), locationCode))
                .filter(item -> normalizedKeyword.isEmpty() || searchableText(item).contains(normalizedKeyword))
                .sorted(Comparator.comparing(ItemSeed::createdAt).reversed())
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

    private ItemSummaryView summary(ItemSeed item) {
        Map<String, CategoryView> categories = dataSource.categories().stream()
                .collect(Collectors.toMap(CategoryView::id, Function.identity()));
        CategoryView category = categories.get(item.categoryId());
        UserSeed owner = dataSource.userById(item.ownerId())
                .orElseThrow(() -> new IllegalStateException("Mock 数据中的发布者不存在：" + item.ownerId()));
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
