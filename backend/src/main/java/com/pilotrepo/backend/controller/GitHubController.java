
package com.pilotrepo.backend.controller;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.pilotrepo.backend.model.ChatMessage;
import com.pilotrepo.backend.model.RepositoryInfo;
import com.pilotrepo.backend.service.ChatService;
import com.pilotrepo.backend.service.CodeChunkingService;
import com.pilotrepo.backend.service.GitHubService;
import com.pilotrepo.backend.service.RepositoryService;

@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "http://localhost:5173")
public class GitHubController {

    private final RepositoryService repositoryService;
    private final ChatService chatService;
    private final GitHubService gitHubService;
    private final CodeChunkingService codeChunkingService;

    public GitHubController(
            RepositoryService repositoryService,
            ChatService chatService,
            GitHubService gitHubService,
            CodeChunkingService codeChunkingService) {

        this.repositoryService = repositoryService;
        this.chatService = chatService;
        this.gitHubService = gitHubService;
        this.codeChunkingService = codeChunkingService;
    }

    @PostMapping("/repositories")
    public ResponseEntity<RepositoryInfo> addRepository(
            @RequestBody RepositoryInfo repository) {

        return ResponseEntity.ok(
                repositoryService.saveRepository(repository));
    }

    @GetMapping("/repositories")
    public ResponseEntity<List<RepositoryInfo>> getRepositories() {

        return ResponseEntity.ok(
                repositoryService.getAllRepositories());
    }

    private final Map<String, Map<String, Object>> jobs = new java.util.concurrent.ConcurrentHashMap<>();
    // One job at a time, so parallel requests do not fight over the quota.
    private final java.util.concurrent.ExecutorService worker =
            java.util.concurrent.Executors.newSingleThreadExecutor();

    @PostMapping("/index")
    public synchronized ResponseEntity<?> indexRepository(@RequestBody Map<String, String> request) {
        String input = request.getOrDefault("repoUrl", "").trim().replaceAll("/+$", "").replaceAll("\\.git$", "");
        if (!input.matches("https://github\\.com/[\\w.-]+/[\\w.-]+")) {
            return ResponseEntity.badRequest().body(Map.of("error",
                    "Enter a link like https://github.com/owner/repository"));
        }
        Map<String, Object> current = jobs.get(input);
        if (current != null && List.of("FETCHING", "INDEXING").contains(current.get("status"))) {
            return ResponseEntity.accepted().body(current);
        }
        set(input, "FETCHING", 0, 0, "Waiting to fetch files");
        worker.submit(() -> run(input));
        return ResponseEntity.accepted().body(jobs.get(input));
    }

    @GetMapping("/index/status")
    public Map<String, Object> status(@RequestParam String repoUrl) {
        return jobs.getOrDefault(repoUrl, Map.of("status", "NONE"));
    }

    private void set(String url, String status, int done, int total, String message) {
        jobs.put(url, Map.of("status", status, "done", done, "total", total,
                "message", message, "repoUrl", url));
    }

    private void run(String url) {
        try {
            set(url, "FETCHING", 0, 0, "Fetching repository files");
            var files = gitHubService.fetchRepositoryFiles(url);
            if (files.isEmpty()) throw new RuntimeException("No supported files were found");
            if (repositoryService.getAllRepositories().stream()
                    .noneMatch(r -> url.equalsIgnoreCase(r.getRepoUrl()))) {
                RepositoryInfo info = new RepositoryInfo();
                info.setRepoName(url.substring(url.lastIndexOf('/') + 1));
                info.setRepoUrl(url);
                repositoryService.saveRepository(info);
            }
            codeChunkingService.indexFiles(url, files, done ->
                    set(url, "INDEXING", done, files.size(), "Indexed " + done + " of " + files.size()
                            + " files. Large projects can pause while the usage limit resets."));
            set(url, "COMPLETED", files.size(), files.size(), "Ready. Ask your first question.");
        } catch (Exception e) {
            e.printStackTrace();
            set(url, "FAILED", 0, 0, "Indexing stopped. Saved progress is kept, so index again to resume.");
        }
    }

    @PostMapping("/chat")
    public ResponseEntity<ChatMessage> saveChat(
            @RequestBody ChatMessage chatMessage) {

        return ResponseEntity.ok(
                chatService.saveMessage(chatMessage));
    }

    @GetMapping("/chat")
    public ResponseEntity<List<ChatMessage>> getChatHistory(
            @RequestParam String repoUrl) {

        return ResponseEntity.ok(
                chatService.getChatHistory(repoUrl));
    }
}
