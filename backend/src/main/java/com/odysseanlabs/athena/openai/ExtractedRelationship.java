package com.odysseanlabs.athena.openai;

import com.fasterxml.jackson.annotation.JsonProperty;

public record ExtractedRelationship(
        @JsonProperty("source_name") String sourceName,
        @JsonProperty("target_name") String targetName,
        String type,
        String evidence,
        Double confidence
) {
}
