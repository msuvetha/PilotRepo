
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
import com.pilotrepo.backend.service.GeminiAnswerService;
import com.pilotrepo.backend.service.SemanticSearchService;

@RestController
@RequestMapping("/api/ask")
@CrossOrigin(origins = "http://localhost:5173")
public class AskController {

    private final SemanticSearchService semanticSearchService;
    private final GeminiAnswerService geminiAnswerService; @org.springframework.beans.factory.annotation.Autowired private com.pilotrepo.backend.repository.CodeChunkRepository fileListRepository;
    @org.springframework.beans.factory.annotation.Autowired
    private com.pilotrepo.backend.service.ChatService chatService;

    public AskController(
            SemanticSearchService semanticSearchService,
            GeminiAnswerService geminiAnswerService) {

        this.semanticSearchService = semanticSearchService;
        this.geminiAnswerService = geminiAnswerService;
    }

    @PostMapping
    public ResponseEntity<?> askQuestion(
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

            // Step 1: Find relevant code using semantic search
            List<CodeChunk> results =
                    semanticSearchService.search(repoUrl, question, 5);

            if (results.isEmpty()) {
                return ResponseEntity.ok(
                        Map.of(
                                "question", question,
                                "answer", "No relevant repository code was found.",
                                "sources", List.of()
                        )
                );
            }

            // Step 2: Prepare code context for Gemini
            List<String> codeContext = new ArrayList<>();

            List<Map<String, Object>> sources = new ArrayList<>();

            for (CodeChunk chunk : results) {

                String context =
                        "File: " + chunk.getFilePath()
                        + "\nChunk: " + chunk.getChunkIndex()
                        + "\nCode:\n" + chunk.getContent();

                codeContext.add(context);

                Map<String, Object> source = new HashMap<>();

                source.put("filePath", chunk.getFilePath());
                source.put("chunkIndex", chunk.getChunkIndex());

                sources.add(source);
            }

            // Step 3: Generate AI answer using Gemini
            var history = chatService.getChatHistory(repoUrl).stream().filter(m -> java.util.Objects.equals(m.getChatId() == null ? "old:" + m.getRepoUrl() : m.getChatId(), request.get("chatId"))).toList();
            StringBuilder prompt = new StringBuilder();
            for (var m : history.subList(Math.max(0, history.size() - 3), history.size())) {
                prompt.append("Earlier question: ").append(m.getQuestion())
                        .append("\nEarlier answer: ").append(m.getAnswer()).append("\n");
            }
            String answer = geminiAnswerService.generateAnswer(
                    prompt.append("All indexed files: ").append(String.join(", ", fileListRepository.findAll().stream().filter(c -> c.getRepoUrl().equals(request.get("repoUrl"))).map(c -> c.getFilePath()).distinct().limit(200).toList())).append("\n").append("Current question: ").append(question).toString(), codeContext);
            var message = new com.pilotrepo.backend.model.ChatMessage();
            message.setRepoUrl(repoUrl); message.setChatId(request.get("chatId"));
            message.setQuestion(question);
            message.setAnswer(answer);
            chatService.saveMessage(message);

            // Step 4: Return the final response
            Map<String, Object> response = new HashMap<>();

            response.put("question", question);
            response.put("answer", answer);
            response.put("totalSources", sources.size());
            response.put("sources", sources);

            return ResponseEntity.ok(response);

        } catch (Exception e) {

            e.printStackTrace();

            return ResponseEntity.internalServerError().body(
                    Map.of("error",
                            e.getMessage() == null
                                    ? "Failed to generate answer"
                                    : e.getMessage()));
        }
    }
}
