package com.odysseanlabs.athena.service;

import com.odysseanlabs.athena.domain.GraphEntity;
import com.odysseanlabs.athena.domain.Project;
import com.odysseanlabs.athena.domain.ProjectStatus;
import com.odysseanlabs.athena.domain.Relationship;
import com.odysseanlabs.athena.openai.ExtractedEntity;
import com.odysseanlabs.athena.openai.ExtractedRelationship;
import com.odysseanlabs.athena.openai.OpenAiService;
import com.odysseanlabs.athena.repository.GraphEntityRepository;
import com.odysseanlabs.athena.repository.ProjectRepository;
import com.odysseanlabs.athena.repository.RelationshipRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;

/**
 * Orchestrates the single-shot extraction pipeline: parse -> Pass 1 (entities)
 * -> resolve/dedupe -> Pass 2 (relationships) -> persist -> mark COMPLETE.
 * Runs off the request thread so the upload endpoint can return immediately.
 */
@Service
public class ProcessingPipelineService {

    private static final Logger log = LoggerFactory.getLogger(ProcessingPipelineService.class);

    private final ProjectRepository projectRepository;
    private final GraphEntityRepository graphEntityRepository;
    private final RelationshipRepository relationshipRepository;
    private final FileParsingService fileParsingService;
    private final OpenAiService openAiService;
    private final EntityResolutionService entityResolutionService;

    public ProcessingPipelineService(ProjectRepository projectRepository,
                                      GraphEntityRepository graphEntityRepository,
                                      RelationshipRepository relationshipRepository,
                                      FileParsingService fileParsingService,
                                      OpenAiService openAiService,
                                      EntityResolutionService entityResolutionService) {
        this.projectRepository = projectRepository;
        this.graphEntityRepository = graphEntityRepository;
        this.relationshipRepository = relationshipRepository;
        this.fileParsingService = fileParsingService;
        this.openAiService = openAiService;
        this.entityResolutionService = entityResolutionService;
    }

    @Async("processingExecutor")
    public void process(UUID projectId, List<Path> files) {
        try {
            markStatus(projectId, ProjectStatus.PROCESSING);

            String combinedText = parseFiles(files);

            List<ExtractedEntity> rawEntities = openAiService.extractEntities(combinedText).entities();
            List<ExtractedEntity> entities = entityResolutionService.deduplicate(rawEntities);

            Map<String, GraphEntity> savedByNormalizedName = persistEntities(projectId, entities);

            List<ExtractedRelationship> relationships =
                    openAiService.extractRelationships(combinedText, entities).relationships();

            persistRelationships(projectId, relationships, savedByNormalizedName);

            markStatus(projectId, ProjectStatus.COMPLETE);
        } catch (Exception e) {
            log.error("Processing failed for project {}", projectId, e);
            markStatus(projectId, ProjectStatus.FAILED);
        }
    }

    private String parseFiles(List<Path> files) {
        StringBuilder combined = new StringBuilder();
        for (Path file : files) {
            combined.append("\n\n--- FILE: ").append(file.getFileName()).append(" ---\n\n");
            combined.append(fileParsingService.extractText(file));
        }
        return combined.toString();
    }

    private Map<String, GraphEntity> persistEntities(UUID projectId, List<ExtractedEntity> entities) {
        Map<String, GraphEntity> savedByNormalizedName = new HashMap<>();
        for (ExtractedEntity extracted : entities) {
            com.odysseanlabs.athena.domain.EntityType type;
            try {
                type = com.odysseanlabs.athena.domain.EntityType.valueOf(extracted.type());
            } catch (IllegalArgumentException | NullPointerException e) {
                log.warn("Skipping entity '{}' with unknown type {}", extracted.name(), extracted.type());
                continue;
            }
            GraphEntity entity = new GraphEntity();
            entity.setProjectId(projectId);
            entity.setType(type);
            entity.setName(extracted.name());
            entity.setDescription(extracted.description());
            entity.setSourceRef(extracted.sourceRef());
            graphEntityRepository.save(entity);
            savedByNormalizedName.put(entityResolutionService.normalize(extracted.name()), entity);
        }
        return savedByNormalizedName;
    }

    private void persistRelationships(UUID projectId,
                                       List<ExtractedRelationship> relationships,
                                       Map<String, GraphEntity> savedByNormalizedName) {
        for (ExtractedRelationship extracted : relationships) {
            GraphEntity source = savedByNormalizedName.get(entityResolutionService.normalize(extracted.sourceName()));
            GraphEntity target = savedByNormalizedName.get(entityResolutionService.normalize(extracted.targetName()));
            if (source == null || target == null) {
                log.warn("Skipping relationship {} -> {} ({}): unresolved entity name",
                        extracted.sourceName(), extracted.targetName(), extracted.type());
                continue;
            }

            Relationship relationship = new Relationship();
            relationship.setProjectId(projectId);
            relationship.setSourceId(source.getId());
            relationship.setTargetId(target.getId());
            try {
                relationship.setType(com.odysseanlabs.athena.domain.RelationshipType.valueOf(extracted.type()));
            } catch (IllegalArgumentException e) {
                log.warn("Skipping relationship with unknown type {}", extracted.type());
                continue;
            }
            relationship.setEvidence(extracted.evidence());
            relationship.setConfidence(extracted.confidence() == null ? null : extracted.confidence().floatValue());
            relationshipRepository.save(relationship);
        }
    }

    private void markStatus(UUID projectId, ProjectStatus status) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new NoSuchElementException("Project not found: " + projectId));
        project.setStatus(status);
        projectRepository.save(project);
    }
}
