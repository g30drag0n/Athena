package com.odysseanlabs.athena.openai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Talks to OpenAI's Responses API (/v1/responses) for the two-pass extraction
 * pipeline. Uses text.format: json_object with temperature 0 for
 * deterministic, parseable output.
 */
@Service
public class OpenAiService {

    private static final Logger log = LoggerFactory.getLogger(OpenAiService.class);

    private static final String ENTITY_TYPES = """
            - PERSON: an individual mentioned by name (e.g. "Sarah Chen")
            - DECISION: an explicit or implicit decision that was made (e.g. "Kill Project Titan")
            - TOPIC: a subject, issue, or theme discussed (e.g. "Q3 budget overrun")
            - MEETING: a meeting, call, or sync referenced (e.g. "Oct 4 leadership sync")
            - DOCUMENT: a memo, report, or file referenced (e.g. "Titan post-mortem memo")
            """;

    private static final String RELATIONSHIP_TYPES = """
            - ATTENDED: a person attended a meeting
            - MADE: a person made a decision
            - DISCUSSED_IN: a topic or decision was discussed in a meeting
            - PRECEDED: a meeting or event preceded a decision
            - INFORMED: a document or topic informed a decision
            - RESPONSIBLE_FOR: a person is responsible for a document or topic
            - ESCALATED_TO: a person escalated a decision or topic to another person (source=escalator, target=person escalated to; e.g. "David Okafor escalated the renewal risk to Maya Singh" → source=David Okafor, target=Maya Singh, type=ESCALATED_TO)
            """;

    private final RestClient restClient;
    private final String model;
    private final ObjectMapper snakeCaseMapper = JsonMapper.builder()
            .propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
            .build();

    public OpenAiService(@Value("${openai.api.key}") String apiKey,
                          @Value("${openai.api.base-url}") String baseUrl,
                          @Value("${openai.api.model}") String model) {
        this.model = model;
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader("Authorization", "Bearer " + apiKey)
                .build();
    }

    public Pass1Result extractEntities(String documentText) {
        String system = """
                You are an information extraction engine. You read raw text from a client's
                business documents (emails, meeting notes, Slack exports) and extract structured
                entities as strict JSON. Always respond with a single JSON object and nothing else.
                """;

        String user = """
                Extract every entity mentioned in the text below. Valid entity types:
                %s

                Rules:
                - Normalize person names: prefer the fullest form used in the text (e.g. "Sarah Chen"
                  rather than "Sarah") and merge references to the same person under one name.
                - Extract implicit decisions as well as explicit ones (e.g. a decision can be implied
                  by "we agreed to wind down Titan" even without the word "decided").
                - Include a source_ref for each entity when you can infer one (e.g. "email thread Oct 4",
                  "Slack #eng-leadership").
                - Do not invent entities that are not supported by the text.

                Respond with JSON in exactly this shape:
                {
                  "entities": [
                    { "type": "PERSON", "name": "Sarah Chen", "description": "VP of Engineering", "source_ref": "email thread Oct 4" }
                  ]
                }

                TEXT:
                %s
                """.formatted(ENTITY_TYPES, documentText);

        String content = callResponses(system, user, 4000);
        return parse(content, Pass1Result.class);
    }

    public Pass2Result extractRelationships(String documentText, List<ExtractedEntity> entities) {
        String entityList = entities.stream()
                .map(e -> "- [%s] %s".formatted(e.type(), e.name()))
                .reduce("", (a, b) -> a + b + "\n");

        String system = """
                You are an information extraction engine. You read raw text plus a list of already
                extracted entities, and identify relationships between those entities as strict JSON.
                Always respond with a single JSON object and nothing else.
                """;

        String user = """
                Given the text and entity list below, identify relationships between entities.
                Valid relationship types:
                %s

                Entities already extracted from this text:
                %s

                Rules:
                - Only reference entities by the exact names given above for source_name/target_name.
                - Include an evidence quote: the exact text (or a close paraphrase) that supports
                  the relationship.
                - Assign a confidence score between 0.0 and 1.0 based on how clearly and directly
                  the relationship is stated in the text (1.0 = explicit, 0.3 = weakly implied).

                Respond with JSON in exactly this shape:
                {
                  "relationships": [
                    { "source_name": "Sarah Chen", "target_name": "Kill Project Titan", "type": "MADE", "evidence": "Sarah Chen wrote 'we agreed to wind down Titan' in the Oct 4 email.", "confidence": 0.91 }
                  ]
                }

                TEXT:
                %s
                """.formatted(RELATIONSHIP_TYPES, entityList, documentText);

        String content = callResponses(system, user, 4000);
        return parse(content, Pass2Result.class);
    }

    private static final int MAX_ATTEMPTS = 3;

    private String callResponses(String instructions, String input, int maxOutputTokens) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("temperature", 0);
        body.put("max_output_tokens", maxOutputTokens);
        body.put("instructions", instructions);
        body.put("input", input);
        body.put("text", Map.of("format", Map.of("type", "json_object")));

        // OpenAI's own docs say 5xx responses are transient and retryable; a single
        // backed-off retry avoids failing the whole pipeline on a one-off hiccup.
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                JsonNode response = restClient.post()
                        .uri("/responses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(body)
                        .retrieve()
                        .body(JsonNode.class);
                return extractOutputText(response);
            } catch (HttpServerErrorException e) {
                if (attempt == MAX_ATTEMPTS) {
                    throw e;
                }
                long backoffMs = 1000L * attempt;
                log.warn("OpenAI returned {} (attempt {}/{}), retrying in {}ms", e.getStatusCode(), attempt, MAX_ATTEMPTS, backoffMs);
                sleep(backoffMs);
            }
        }
        throw new IllegalStateException("Unreachable");
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(e);
        }
    }

    /**
     * The Responses API returns an "output" array that can contain non-message
     * items (e.g. reasoning) before the final assistant message, so we scan for
     * the message item rather than assuming output[0].
     */
    private String extractOutputText(JsonNode response) {
        StringBuilder text = new StringBuilder();
        for (JsonNode outputItem : response.path("output")) {
            if (!"message".equals(outputItem.path("type").asText())) {
                continue;
            }
            for (JsonNode contentItem : outputItem.path("content")) {
                if ("output_text".equals(contentItem.path("type").asText())) {
                    text.append(contentItem.path("text").asText());
                }
            }
        }
        if (text.isEmpty()) {
            throw new IllegalStateException("OpenAI response contained no output_text: " + response);
        }
        return text.toString();
    }

    private <T> T parse(String json, Class<T> type) {
        try {
            return snakeCaseMapper.readValue(json, type);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to parse OpenAI response as " + type.getSimpleName() + ": " + json, e);
        }
    }
}
