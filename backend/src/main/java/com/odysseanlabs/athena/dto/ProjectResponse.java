package com.odysseanlabs.athena.dto;

import com.odysseanlabs.athena.domain.Project;

import java.time.Instant;
import java.util.UUID;

public record ProjectResponse(UUID id, String name, String status, Instant createdAt) {

    public static ProjectResponse from(Project project) {
        return new ProjectResponse(project.getId(), project.getName(), project.getStatus().name(), project.getCreatedAt());
    }
}
