
package com.pilotrepo.backend.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pilotrepo.backend.model.CodeChunk;
import com.pilotrepo.backend.repository.CodeChunkRepository;

@Service
public class CodeChunkingService {

    private final CodeChunkRepository codeChunkRepository;
    private final GeminiEmbeddingService geminiEmbeddingService;
    private final ObjectMapper objectMapper;

    public CodeChunkingService(
            CodeChunkRepository codeChunkRepository,
            GeminiEmbeddingService geminiEmbeddingService) {

        this.codeChunkRepository = codeChunkRepository;
        this.geminiEmbeddingService = geminiEmbeddingService;
        this.objectMapper = new ObjectMapper();
    }

    public int indexFiles(
            String repoUrl,
            List<Map<String, String>> files,
            java.util.function.IntConsumer progress) throws Exception {

        System.out.println("STARTING REPOSITORY INDEXING");
        System.out.println("TOTAL FILES RECEIVED: " + files.size());

        // Load previously indexed chunks.
        List<CodeChunk> savedChunks =
                codeChunkRepository.findByRepoUrl(repoUrl);

        Map<String, CodeChunk> existingChunks = new HashMap<>();

        for (CodeChunk chunk : savedChunks) {

            String key = createKey(
                    chunk.getFilePath(),
                    chunk.getChunkIndex());

            CodeChunk duplicate = existingChunks.put(key, chunk);
            if (duplicate != null) codeChunkRepository.delete(duplicate);
        }

        Set<String> activeChunkKeys = new HashSet<>();

        int totalChunks = 0;
        int newlyEmbeddedChunks = 0;
        int reusedChunks = 0;

        int chunkSize = 4000;
        int overlap = 300;

        int filesDone = 0;
        for (Map<String, String> file : files) {
            progress.accept(filesDone++);

            String filePath = file.get("path");
            String content = file.get("content");

            if (content == null || content.isBlank()) {

                System.out.println(
                        "SKIPPING EMPTY FILE: " + filePath);

                continue;
            }

            int start = 0;
            int chunkIndex = 0;

            while (start < content.length()) {

                int end = Math.min(
                        start + chunkSize,
                        content.length());

                String chunkContent =
                        content.substring(start, end);

                String key = createKey(filePath, chunkIndex);

                activeChunkKeys.add(key);

                CodeChunk existingChunk =
                        existingChunks.get(key);

                // Reuse an existing embedding if content is unchanged.
                if (existingChunk != null
                        && chunkContent.equals(existingChunk.getContent())
                        && existingChunk.getEmbedding() != null
                        && existingChunk.getEmbedding().split(",").length == 768) {

                    System.out.println(
                            "SKIPPING ALREADY INDEXED CHUNK: "
                            + filePath + " | CHUNK: " + chunkIndex);

                    reusedChunks++;

                } else {

                    System.out.println(
                            "GENERATING EMBEDDING: "
                            + filePath + " | CHUNK: " + chunkIndex);

                    List<Double> embedding =
                            geminiEmbeddingService.generateEmbedding(
                                    chunkContent);

                    System.out.println(
                            "EMBEDDING GENERATED: "
                            + embedding.size() + " dimensions");

                    CodeChunk chunk;

                    if (existingChunk != null) {
                        chunk = existingChunk;
                    } else {
                        chunk = new CodeChunk();
                    }

                    chunk.setRepoUrl(repoUrl);
                    chunk.setFilePath(filePath);
                    chunk.setChunkIndex(chunkIndex);
                    chunk.setContent(chunkContent);

                    chunk.setEmbedding(
                            objectMapper.writeValueAsString(embedding));

                    // Save immediately so progress survives quota errors.
                    CodeChunk savedChunk =
                            codeChunkRepository.save(chunk);

                    existingChunks.put(key, savedChunk);

                    newlyEmbeddedChunks++;

                    System.out.println(
                            "CHUNK SAVED SUCCESSFULLY: "
                            + filePath + " | CHUNK: " + chunkIndex);
                }

                totalChunks++;
                chunkIndex++;

                if (end == content.length()) {
                    break;
                }

                start = end - overlap;
            }
        }

        // Delete outdated chunks only after all files are indexed.
        List<CodeChunk> outdatedChunks = new ArrayList<>();

        for (Map.Entry<String, CodeChunk> entry
                : existingChunks.entrySet()) {

            if (!activeChunkKeys.contains(entry.getKey())) {
                outdatedChunks.add(entry.getValue());
            }
        }

        if (!outdatedChunks.isEmpty()) {

            codeChunkRepository.deleteAll(outdatedChunks);

            System.out.println(
                    "OUTDATED CHUNKS REMOVED: "
                    + outdatedChunks.size());
        }

        System.out.println("--------------------------------");
        System.out.println("REPOSITORY INDEXING COMPLETED");
        System.out.println("TOTAL CHUNKS: " + totalChunks);
        System.out.println("NEW EMBEDDINGS: " + newlyEmbeddedChunks);
        System.out.println("REUSED EMBEDDINGS: " + reusedChunks);
        System.out.println("--------------------------------");

        return totalChunks;
    }

    private String createKey(String filePath, int chunkIndex) {
        return filePath + "#" + chunkIndex;
    }
}
