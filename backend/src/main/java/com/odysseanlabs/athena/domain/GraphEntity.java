package com.odysseanlabs.athena.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * Maps to the "entity" table. Named GraphEntity (not "Entity") to avoid clashing
 * with the jakarta.persistence.Entity annotation in this same package.
 */
@jakarta.persistence.Entity
@Table(name = "entity")
@Getter
@Setter
@NoArgsConstructor
public class GraphEntity {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EntityType type;

    @Column(nullable = false, length = 500)
    private String name;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "source_ref", columnDefinition = "TEXT")
    private String sourceRef;

    @Column(columnDefinition = "TEXT")
    private String metadata;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }
}
