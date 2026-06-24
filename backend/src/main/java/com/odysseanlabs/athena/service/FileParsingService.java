package com.odysseanlabs.athena.service;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Extracts raw text from uploaded files. .txt, .eml and .mbox are all
 * line-oriented text formats so they're read as plain text for the MVP;
 * .pdf is parsed with PDFBox.
 */
@Service
public class FileParsingService {

    public String extractText(Path file) {
        String filename = file.getFileName().toString().toLowerCase();
        try {
            if (filename.endsWith(".pdf")) {
                return extractPdf(file);
            }
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to extract text from " + filename, e);
        }
    }

    private String extractPdf(Path file) throws IOException {
        try (PDDocument document = Loader.loadPDF(file.toFile())) {
            return new PDFTextStripper().getText(document);
        }
    }
}
