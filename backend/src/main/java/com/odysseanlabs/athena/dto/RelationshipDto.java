package com.odysseanlabs.athena.dto;

import com.odysseanlabs.athena.domain.Relationship;

import java.util.UUID;

public record RelationshipDto(UUID id, UUID sourceId, UUID targetId, String type, String evidence, Float confidence) {

    public static RelationshipDto from(Relationship relationship) {
        return new RelationshipDto(relationship.getId(), relationship.getSourceId(), relationship.getTargetId(),
                relationship.getType().name(), relationship.getEvidence(), relationship.getConfidence());
    }
}
