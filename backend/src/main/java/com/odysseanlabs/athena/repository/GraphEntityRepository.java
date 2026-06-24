package com.odysseanlabs.athena.repository;

import com.odysseanlabs.athena.domain.GraphEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface GraphEntityRepository extends JpaRepository<GraphEntity, UUID> {

    List<GraphEntity> findByProjectId(UUID projectId);
}
