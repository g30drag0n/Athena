package com.odysseanlabs.athena.controller;

import com.odysseanlabs.athena.domain.GraphEntity;
import com.odysseanlabs.athena.domain.Project;
import com.odysseanlabs.athena.domain.Relationship;
import com.odysseanlabs.athena.dto.EntityDto;
import com.odysseanlabs.athena.dto.GraphResponse;
import com.odysseanlabs.athena.dto.ProjectResponse;
import com.odysseanlabs.athena.dto.RelationshipDto;
import com.odysseanlabs.athena.dto.UploadResponse;
import com.odysseanlabs.athena.repository.GraphEntityRepository;
import com.odysseanlabs.athena.repository.ProjectRepository;
import com.odysseanlabs.athena.repository.RelationshipRepository;
import com.odysseanlabs.athena.service.CypherExportService;
import com.odysseanlabs.athena.service.FileStorageService;
import com.odysseanlabs.athena.service.ProcessingPipelineService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

@RestController
@RequestMapping("/api/projects")
public class ProjectController {

    private final ProjectRepository projectRepository;
    private final GraphEntityRepository graphEntityRepository;
    private final RelationshipRepository relationshipRepository;
    private final FileStorageService fileStorageService;
    private final ProcessingPipelineService processingPipelineService;
    private final CypherExportService cypherExportService;

    public ProjectController(ProjectRepository projectRepository,
                              GraphEntityRepository graphEntityRepository,
                              RelationshipRepository relationshipRepository,
                              FileStorageService fileStorageService,
                              ProcessingPipelineService processingPipelineService,
                              CypherExportService cypherExportService) {
        this.projectRepository = projectRepository;
        this.graphEntityRepository = graphEntityRepository;
        this.relationshipRepository = relationshipRepository;
        this.fileStorageService = fileStorageService;
        this.processingPipelineService = processingPipelineService;
        this.cypherExportService = cypherExportService;
    }

    @PostMapping
    public UploadResponse upload(@RequestParam("name") String name,
                                  @RequestParam("files") List<MultipartFile> files) {
        Project project = new Project();
        project.setName(name);
        project = projectRepository.save(project);

        List<Path> storedPaths = fileStorageService.store(project.getId(), files);
        processingPipelineService.process(project.getId(), storedPaths);

        return new UploadResponse(project.getId());
    }

    @GetMapping("/{id}")
    public ProjectResponse get(@PathVariable UUID id) {
        return ProjectResponse.from(findProject(id));
    }

    @GetMapping("/{id}/graph")
    public GraphResponse graph(@PathVariable UUID id) {
        findProject(id); // 404 if missing
        List<EntityDto> entities = graphEntityRepository.findByProjectId(id).stream()
                .map(EntityDto::from)
                .toList();
        List<RelationshipDto> relationships = relationshipRepository.findByProjectId(id).stream()
                .map(RelationshipDto::from)
                .toList();
        return new GraphResponse(entities, relationships);
    }

    @GetMapping("/{id}/cypher")
    public ResponseEntity<String> cypher(@PathVariable UUID id) {
        Project project = findProject(id);
        String cypher = cypherExportService.buildCypher(project);
        String filename = (project.getName() == null ? "athena-export" : project.getName().replaceAll("\\s+", "_")) + ".cypher";

        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_PLAIN)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename).build().toString())
                .body(cypher);
    }

    private Project findProject(UUID id) {
        return projectRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Project not found: " + id));
    }
}
