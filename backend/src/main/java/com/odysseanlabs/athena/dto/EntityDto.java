package com.odysseanlabs.athena.dto;

import com.odysseanlabs.athena.domain.GraphEntity;

import java.util.UUID;

public record EntityDto(UUID id, String type, String name, String description, String sourceRef) {

    public static EntityDto from(GraphEntity entity) {
        return new EntityDto(entity.getId(), entity.getType().name(), entity.getName(),
                entity.getDescription(), entity.getSourceRef());
    }
}
