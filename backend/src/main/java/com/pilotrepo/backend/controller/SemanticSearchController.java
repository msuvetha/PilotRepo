
package com.pilotrepo.backend.controller;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.pilotrepo.backend.model.CodeChunk;
import com.pilotrepo.backend.service.SemanticSearchService;

@RestController
@RequestMapping("/api/search")
@CrossOrigin(origins = "http://localhost:5173")
public class SemanticSearchController {

    private final SemanticSearchService semanticSearchService;

    public SemanticSearchController(
            SemanticSearchService semanticSearchService) {

        this.semanticSearchService = semanticSearchService;
    }

    @PostMapping
    public ResponseEntity<?> searchRepository(
            @RequestBody Map<String, String> request) {

        try {
            String repoUrl = request.get("repoUrl");
            String question = request.get("question");

            if (repoUrl == null || repoUrl.isBlank()
                    || question == null || question.isBlank()) {

                return ResponseEntity.badRequest().body(
                        Map.of("error",
                                "Repository URL and question are required"));
            }

            List<CodeChunk> results =
                    semanticSearchService.search(repoUrl, question, 5);

            List<Map<String, Object>> cleanResults =
                    new ArrayList<>();

            for (CodeChunk chunk : results) {

                Map<String, Object> item = new HashMap<>();

                item.put("filePath", chunk.getFilePath());
                item.put("chunkIndex", chunk.getChunkIndex());
                item.put("content", chunk.getContent());

                cleanResults.add(item);
            }

            Map<String, Object> response = new HashMap<>();

            response.put("question", question);
            response.put("totalResults", cleanResults.size());
            response.put("results", cleanResults);

            return ResponseEntity.ok(response);

        } catch (Exception e) {

            e.printStackTrace();

            return ResponseEntity.internalServerError().body(
                    Map.of("error",
                            e.getMessage() == null
                                    ? "Search failed"
                                    : e.getMessage()));
        }
    }
}
