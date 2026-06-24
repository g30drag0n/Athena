package com.odysseanlabs.athena.repository;

import com.odysseanlabs.athena.domain.Relationship;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface RelationshipRepository extends JpaRepository<Relationship, UUID> {

    List<Relationship> findByProjectId(UUID projectId);
}
