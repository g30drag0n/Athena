package com.odysseanlabs.athena.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class FileStorageService {

    private final Path uploadRoot;

    public FileStorageService(@Value("${athena.upload.dir}") String uploadDir) {
        this.uploadRoot = Path.of(uploadDir).toAbsolutePath().normalize();
    }

    /**
     * Persists the uploaded files to disk under {uploadRoot}/{projectId}/ and
     * returns the paths they were written to.
     */
    public List<Path> store(UUID projectId, List<MultipartFile> files) {
        Path projectDir = uploadRoot.resolve(projectId.toString());
        try {
            Files.createDirectories(projectDir);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to create upload directory for project " + projectId, e);
        }

        List<Path> stored = new ArrayList<>();
        for (MultipartFile file : files) {
            String filename = StringUtils.cleanPath(file.getOriginalFilename() != null
                    ? file.getOriginalFilename()
                    : UUID.randomUUID().toString());
            Path target = projectDir.resolve(filename);
            try {
                file.transferTo(target);
            } catch (IOException e) {
                throw new UncheckedIOException("Failed to store file " + filename, e);
            }
            stored.add(target);
        }
        return stored;
    }
}
