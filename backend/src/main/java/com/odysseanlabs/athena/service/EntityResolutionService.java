package com.odysseanlabs.athena.service;

import com.odysseanlabs.athena.openai.ExtractedEntity;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Deduplicates entities extracted from Pass 1 by exact-match-after-normalization
 * on name. The AI is instructed to normalize obvious name variations itself
 * (e.g. "Sarah" vs "Sarah Chen"); this is the mechanical backstop.
 */
@Service
public class EntityResolutionService {

    public List<ExtractedEntity> deduplicate(List<ExtractedEntity> entities) {
        Map<String, ExtractedEntity> byNormalizedName = new LinkedHashMap<>();
        for (ExtractedEntity entity : entities) {
            String key = normalize(entity.name());
            byNormalizedName.putIfAbsent(key, entity);
        }
        return new ArrayList<>(byNormalizedName.values());
    }

    public String normalize(String name) {
        return name == null ? "" : name.trim().toLowerCase();
    }
}
