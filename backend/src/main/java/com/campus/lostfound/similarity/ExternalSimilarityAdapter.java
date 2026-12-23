package com.campus.lostfound.similarity;

import java.util.List;

/**
 * 外部模型隔离端口。实现方只能接收已经移除私密字段的公开特征。
 */
public interface ExternalSimilarityAdapter {
    boolean isConfigured();

    List<ExternalScore> rerank(
            SimilarityService.PublicItemFeatures source,
            List<SimilarityService.PublicItemFeatures> candidates,
            int limit
    );

    record ExternalScore(String itemId, double score, List<SimilarityService.SimilarityFactor> factors) {
    }
}
