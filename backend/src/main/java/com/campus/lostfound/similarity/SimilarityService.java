package com.campus.lostfound.similarity;

import com.campus.lostfound.catalog.application.ItemSummaryView;
import com.campus.lostfound.catalog.application.UserSummary;
import com.campus.lostfound.catalog.domain.CatalogDataSource;
import com.campus.lostfound.catalog.domain.CategoryView;
import com.campus.lostfound.catalog.domain.ItemImageSeed;
import com.campus.lostfound.catalog.domain.ItemSeed;
import com.campus.lostfound.catalog.domain.UserSeed;
import com.campus.lostfound.common.exception.BusinessRuleException;
import com.campus.lostfound.common.exception.ResourceNotFoundException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class SimilarityService {

    public static final String DISCLAIMER = "推荐仅供线索参考，请人工核验物品归属。";
    private final CatalogDataSource dataSource;
    private final ExternalSimilarityAdapter externalAdapter;

    public SimilarityService(CatalogDataSource dataSource, ExternalSimilarityAdapter externalAdapter) {
        this.dataSource = dataSource;
        this.externalAdapter = externalAdapter;
    }

    public SimilarityResult findSimilar(String itemId, int limit) {
        if (limit < 1 || limit > 10) {
            throw BusinessRuleException.unprocessable("VALIDATION_ERROR", "limit 需在 1–10 之间");
        }
        ItemSeed source = dataSource.itemById(itemId)
                .orElseThrow(() -> new ResourceNotFoundException("源记录不存在"));
        String oppositeType = "LOST".equals(source.itemType()) ? "FOUND" : "LOST";
        List<ItemSeed> candidates = dataSource.items().stream()
                .filter(item -> !item.id().equals(source.id()))
                .filter(item -> oppositeType.equals(item.itemType()))
                .filter(item -> "PUBLIC".equals(item.visibilityStatus()))
                .filter(item -> Set.of("OPEN", "MATCHING").contains(item.status()))
                .toList();

        List<ScoredCandidate> scored;
        String mode = "LOCAL_BASELINE";
        boolean degraded = false;
        String degradedReason = null;
        if (externalAdapter.isConfigured()) {
            try {
                Map<String, ItemSeed> candidatesById = candidates.stream()
                        .collect(Collectors.toMap(ItemSeed::id, Function.identity()));
                scored = externalAdapter.rerank(publicFeatures(source),
                                candidates.stream().map(this::publicFeatures).toList(), limit).stream()
                        .filter(external -> candidatesById.containsKey(external.itemId()))
                        .map(external -> new ScoredCandidate(candidatesById.get(external.itemId()),
                                external.score(), external.factors()))
                        .toList();
                mode = "EXTERNAL_AI";
            } catch (RuntimeException exception) {
                scored = localScores(source, candidates, limit);
                degraded = true;
                degradedReason = "外部 AI 服务暂时不可用，已回退本地规则匹配。";
            }
        } else {
            scored = localScores(source, candidates, limit);
            degraded = true;
            degradedReason = "外部 AI 服务未配置，已使用本地规则匹配。";
        }

        List<SimilarityCandidate> result = scored.stream()
                .filter(candidate -> candidate.score() >= 0.25)
                .sorted(Comparator.comparingDouble(ScoredCandidate::score).reversed())
                .limit(limit)
                .map(candidate -> new SimilarityCandidate(summary(candidate.item()), round(candidate.score()),
                        level(candidate.score()), candidate.factors()))
                .toList();
        return new SimilarityResult(source.id(), mode, degraded, degradedReason, DISCLAIMER, result);
    }

    private List<ScoredCandidate> localScores(ItemSeed source, List<ItemSeed> candidates, int limit) {
        return candidates.stream()
                .map(candidate -> score(source, candidate))
                .filter(candidate -> candidate.score() >= 0.25)
                .sorted(Comparator.comparingDouble(ScoredCandidate::score).reversed())
                .limit(limit)
                .toList();
    }

    private ScoredCandidate score(ItemSeed source, ItemSeed candidate) {
        double category = source.categoryId().equals(candidate.categoryId()) ? 1.0 : 0.0;
        double keyword = jaccard(textUnits(source.title() + " " + source.publicDescription()),
                textUnits(candidate.title() + " " + candidate.publicDescription()));
        double location = locationSimilarity(source, candidate);
        double time = timeSimilarity(source, candidate);

        List<SimilarityFactor> factors = new ArrayList<>();
        factors.add(new SimilarityFactor("CATEGORY",
                category > 0 ? "物品类别相同" : "物品类别不同", round(0.30 * category)));
        factors.add(new SimilarityFactor("KEYWORD",
                keyword > 0.35 ? "公开描述存在较多共同特征" : keyword > 0 ? "公开描述存在少量共同特征" : "未发现共同关键词",
                round(0.30 * keyword)));
        factors.add(new SimilarityFactor("LOCATION",
                location > 0.7 ? "发生地点相同或高度接近" : location > 0 ? "地点描述存在关联" : "地点关联较弱",
                round(0.20 * location)));
        factors.add(new SimilarityFactor("TIME",
                time > 0.7 ? "发生时间接近" : time > 0 ? "发生时间处于可关联范围" : "发生时间相距较远",
                round(0.20 * time)));
        double total = 0.30 * category + 0.30 * keyword + 0.20 * location + 0.20 * time;
        return new ScoredCandidate(candidate, round(total), List.copyOf(factors));
    }

    private double locationSimilarity(ItemSeed source, ItemSeed candidate) {
        if (source.locationCode() != null && source.locationCode().equalsIgnoreCase(candidate.locationCode())) {
            return 1.0;
        }
        return jaccard(textUnits(source.locationText()), textUnits(candidate.locationText()));
    }

    private double timeSimilarity(ItemSeed source, ItemSeed candidate) {
        try {
            Instant sourceMid = midpoint(Instant.parse(source.occurredStartAt()), Instant.parse(source.occurredEndAt()));
            Instant candidateMid = midpoint(Instant.parse(candidate.occurredStartAt()), Instant.parse(candidate.occurredEndAt()));
            long hours = Math.abs(Duration.between(sourceMid, candidateMid).toHours());
            if (hours <= 6) return 1.0;
            if (hours <= 24) return 0.8;
            if (hours <= 72) return 0.5;
            if (hours <= 168) return 0.25;
            return 0.0;
        } catch (DateTimeParseException exception) {
            return 0.0;
        }
    }

    private Instant midpoint(Instant start, Instant end) {
        return start.plusMillis(Duration.between(start, end).toMillis() / 2);
    }

    private Set<String> textUnits(String input) {
        String normalized = input == null ? "" : input.toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{IsHan}a-z0-9]+", " ").trim();
        Set<String> units = new HashSet<>();
        for (String token : normalized.split("\\s+")) {
            if (token.isBlank()) continue;
            if (token.matches("[a-z0-9]+")) {
                units.add(token);
            }
            for (int index = 0; index < token.length() - 1; index++) {
                units.add(token.substring(index, index + 2));
            }
        }
        return units;
    }

    private double jaccard(Set<String> left, Set<String> right) {
        if (left.isEmpty() || right.isEmpty()) return 0.0;
        Set<String> intersection = new HashSet<>(left);
        intersection.retainAll(right);
        Set<String> union = new HashSet<>(left);
        union.addAll(right);
        return union.isEmpty() ? 0.0 : (double) intersection.size() / union.size();
    }

    private String level(double score) {
        if (score >= 0.70) return "HIGH";
        if (score >= 0.45) return "MEDIUM";
        return "LOW";
    }

    private double round(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    private PublicItemFeatures publicFeatures(ItemSeed item) {
        return new PublicItemFeatures(item.id(), item.itemType(), item.categoryId(), item.title(),
                item.publicDescription(), item.occurredStartAt(), item.occurredEndAt(), item.locationText(),
                item.locationCode());
    }

    private ItemSummaryView summary(ItemSeed item) {
        CategoryView category = dataSource.categories().stream().filter(value -> value.id().equals(item.categoryId()))
                .findFirst().orElseThrow(() -> new IllegalStateException("记录分类不存在"));
        UserSeed owner = dataSource.userById(item.ownerId())
                .orElseThrow(() -> new IllegalStateException("记录发布者不存在"));
        String cover = dataSource.images().stream().filter(image -> image.itemId().equals(item.id()))
                .min(Comparator.comparingInt(ItemImageSeed::sortOrder)).map(ItemImageSeed::thumbnailUrl).orElse(null);
        return new ItemSummaryView(item.id(), item.itemType(), category, item.title(), item.publicDescription(),
                item.occurredStartAt(), item.occurredEndAt(), item.locationText(), item.locationCode(), item.contactPolicy(),
                item.status(), item.visibilityStatus(), new UserSummary(owner.id(), owner.displayName(), owner.avatarUrl()),
                cover, item.createdAt(), item.updatedAt(), item.version());
    }

    public record SimilarityResult(
            String sourceItemId, String mode, boolean degraded, String degradedReason, String disclaimer,
            List<SimilarityCandidate> candidates
    ) {
    }

    public record SimilarityCandidate(
            ItemSummaryView item, double score, String level, List<SimilarityFactor> factors
    ) {
    }

    public record SimilarityFactor(String type, String description, double contribution) {
    }

    public record ScoredCandidate(ItemSeed item, double score, List<SimilarityFactor> factors) {
    }

    public record PublicItemFeatures(
            String id, String itemType, String categoryId, String title, String publicDescription,
            String occurredStartAt, String occurredEndAt, String locationText, String locationCode
    ) {
    }
}
