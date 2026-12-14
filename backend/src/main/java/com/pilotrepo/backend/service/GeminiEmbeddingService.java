
package com.pilotrepo.backend.service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

@Service
public class GeminiEmbeddingService {

    private final HttpClient httpClient =
            HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(15))
                    .build();

    private final ObjectMapper objectMapper = new ObjectMapper();

    private static final int MAX_ATTEMPTS = 12;

    public List<Double> generateEmbedding(String text) throws Exception {
        return createEmbedding(text, "RETRIEVAL_DOCUMENT");
    }

    public List<Double> generateQueryEmbedding(String text) throws Exception {
        return createEmbedding(text, "RETRIEVAL_QUERY");
    }

    private List<Double> createEmbedding(
            String text, String taskType) throws Exception {

        String apiKey = System.getenv("GEMINI_API_KEY");

        if (apiKey == null || apiKey.isBlank()) {
            throw new RuntimeException(
                    "GEMINI_API_KEY environment variable is missing");
        }

        String apiUrl =
                "https://generativelanguage.googleapis.com/v1beta/models/"
                + "gemini-embedding-001:embedContent";

        ObjectNode requestBody = objectMapper.createObjectNode();

        ObjectNode content = requestBody.putObject("content");

        content.putArray("parts")
                .addObject()
                .put("text", text);

        ObjectNode config = requestBody;
        config.put("taskType", taskType);
        config.put("outputDimensionality", 768);

        String requestJson =
                objectMapper.writeValueAsString(requestBody);

        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(apiUrl))
                    .timeout(Duration.ofSeconds(60))
                    .header("Content-Type", "application/json")
                    .header("x-goog-api-key", apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(requestJson))
                    .build();

            HttpResponse<String> response = httpClient.send(
                    request,
                    HttpResponse.BodyHandlers.ofString());

            int status = response.statusCode();

            System.out.println(
                    "GEMINI EMBEDDING HTTP STATUS: " + status);

            if (status == 429 || status >= 500) {
                // Questions fail fast; background indexing waits and retries.
                if (taskType.equals("RETRIEVAL_QUERY") && attempt >= 2)
                    throw new RuntimeException("The service is busy. Please try again in a minute.");

                if (attempt == MAX_ATTEMPTS) {
                    throw new RuntimeException(
                            "Gemini quota exceeded after "
                            + MAX_ATTEMPTS + " attempts: "
                            + response.body());
                }

                long waitTime = getRetryDelay(response.body());

                System.out.println(
                        "GEMINI QUOTA EXCEEDED. RETRYING AFTER "
                        + waitTime / 1000 + " SECONDS. ATTEMPT "
                        + (attempt + 1));

                Thread.sleep(waitTime);

                continue;
            }

            if (status != 200) {
                throw new RuntimeException(
                        "Gemini API error: " + response.body());
            }

            JsonNode responseJson =
                    objectMapper.readTree(response.body());

            JsonNode values =
                    responseJson.path("embedding").path("values");

            if (!values.isArray() || values.isEmpty()) {
                throw new RuntimeException(
                        "Gemini returned an empty embedding");
            }

            List<Double> embedding = new ArrayList<>();

            for (JsonNode value : values) {
                embedding.add(value.asDouble());
            }

            return embedding;
        }

        throw new RuntimeException("Gemini embedding generation failed");
    }

    private long getRetryDelay(String responseBody) {

        try {
            JsonNode root = objectMapper.readTree(responseBody);
            JsonNode details = root.path("error").path("details");

            for (JsonNode detail : details) {

                if (detail.path("@type").asText()
                        .contains("RetryInfo")) {

                    String retryDelay =
                            detail.path("retryDelay").asText();

                    Matcher matcher = Pattern
                            .compile("(\\d+(?:\\.\\d+)?)s")
                            .matcher(retryDelay);

                    if (matcher.find()) {

                        double seconds =
                                Double.parseDouble(matcher.group(1));

                        return (long) (seconds * 1000) + 1000;
                    }
                }
            }

        } catch (Exception e) {
            System.err.println(
                    "COULD NOT READ GEMINI RETRY TIME");
        }

        // Default wait if Google does not provide a retry duration.
        return 60000;
    }
}
