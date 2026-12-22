package com.campus.lostfound.similarity;

import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class DisabledExternalSimilarityAdapter implements ExternalSimilarityAdapter {
    @Override
    public boolean isConfigured() {
        return false;
    }

    @Override
    public List<ExternalScore> rerank(
            SimilarityService.PublicItemFeatures source,
            List<SimilarityService.PublicItemFeatures> candidates,
            int limit
    ) {
        throw new IllegalStateException("外部 AI 服务未配置");
    }
}
