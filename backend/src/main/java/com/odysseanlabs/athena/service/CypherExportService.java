package com.odysseanlabs.athena.service;

import com.odysseanlabs.athena.domain.GraphEntity;
import com.odysseanlabs.athena.domain.Project;
import com.odysseanlabs.athena.domain.Relationship;
import com.odysseanlabs.athena.repository.GraphEntityRepository;
import com.odysseanlabs.athena.repository.RelationshipRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Builds a plain .cypher text export via string concatenation. No Neo4j
 * driver/dependency involved.
 */
@Service
public class CypherExportService {

    private final GraphEntityRepository graphEntityRepository;
    private final RelationshipRepository relationshipRepository;

    public CypherExportService(GraphEntityRepository graphEntityRepository,
                                RelationshipRepository relationshipRepository) {
        this.graphEntityRepository = graphEntityRepository;
        this.relationshipRepository = relationshipRepository;
    }

    public String buildCypher(Project project) {
        List<GraphEntity> entities = graphEntityRepository.findByProjectId(project.getId());
        List<Relationship> relationships = relationshipRepository.findByProjectId(project.getId());
        Map<UUID, GraphEntity> entityById = entities.stream()
                .collect(Collectors.toMap(GraphEntity::getId, e -> e));

        StringBuilder sb = new StringBuilder();
        sb.append("// Athena by Odyssean Labs — Project: ").append(project.getName()).append("\n");
        sb.append("// Generated: ").append(Instant.now()).append("\n\n");

        sb.append("// Entities\n");
        for (GraphEntity entity : entities) {
            sb.append("CREATE (e_").append(uuidToIdentifier(entity.getId())).append(":").append(entity.getType())
                    .append(" {name: \"").append(escape(entity.getName())).append("\", description: \"")
                    .append(escape(entity.getDescription())).append("\"});\n");
        }

        sb.append("\n// Relationships\n");
        for (Relationship relationship : relationships) {
            GraphEntity source = entityById.get(relationship.getSourceId());
            GraphEntity target = entityById.get(relationship.getTargetId());
            if (source == null || target == null) {
                continue;
            }
            sb.append("MATCH (a {name: \"").append(escape(source.getName())).append("\"}), (b {name: \"")
                    .append(escape(target.getName())).append("\"})\n");
            sb.append("CREATE (a)-[:").append(relationship.getType()).append(" {evidence: \"")
                    .append(escape(relationship.getEvidence())).append("\", confidence: ")
                    .append(relationship.getConfidence() == null ? "null" : relationship.getConfidence())
                    .append("}]->(b);\n");
        }

        return sb.toString();
    }

    private String uuidToIdentifier(UUID id) {
        return id.toString().replace("-", "");
    }

    private String escape(String value) {
        return value == null ? "" : value.replace("\"", "\\\"").replace("\n", " ");
    }
}
