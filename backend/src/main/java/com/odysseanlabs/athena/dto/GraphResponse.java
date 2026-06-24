package com.odysseanlabs.athena.dto;

import java.util.List;

public record GraphResponse(List<EntityDto> entities, List<RelationshipDto> relationships) {
}
