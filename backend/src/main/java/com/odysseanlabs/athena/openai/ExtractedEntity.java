package com.odysseanlabs.athena.openai;

import com.fasterxml.jackson.annotation.JsonProperty;

public record ExtractedEntity(
        String type,
        String name,
        String description,
        @JsonProperty("source_ref") String sourceRef
) {
}
