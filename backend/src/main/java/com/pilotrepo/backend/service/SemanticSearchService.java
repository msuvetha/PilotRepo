
package com.pilotrepo.backend.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.pilotrepo.backend.model.CodeChunk;
import com.pilotrepo.backend.repository.CodeChunkRepository;

@Service
public class SemanticSearchService {

    private final CodeChunkRepository codeChunkRepository;
    private final GeminiEmbeddingService geminiEmbeddingService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public SemanticSearchService(
            CodeChunkRepository codeChunkRepository,
            GeminiEmbeddingService geminiEmbeddingService) {

        this.codeChunkRepository = codeChunkRepository;
        this.geminiEmbeddingService = geminiEmbeddingService;
    }

    public List<CodeChunk> search(
            String repoUrl, String question, int limit) throws Exception {

        // Generate embedding for the user's question
        List<Double> queryEmbedding =
                geminiEmbeddingService.generateQueryEmbedding(question);

        // Fetch repository code chunks from MySQL
        List<CodeChunk> chunks =
                codeChunkRepository.findByRepoUrl(repoUrl);

        List<SearchResult> results = new ArrayList<>();

        for (CodeChunk chunk : chunks) {

            if (chunk.getEmbedding() == null ||
                    chunk.getEmbedding().isBlank()) {
                continue;
            }

            List<Double> storedEmbedding =
                    objectMapper.readValue(
                            chunk.getEmbedding(),
                            new TypeReference<List<Double>>() {});

            double similarity =
                    cosineSimilarity(queryEmbedding, storedEmbedding);

            results.add(new SearchResult(chunk, similarity));
        }

        // Sort by highest similarity
        results.sort(
                Comparator.comparingDouble(SearchResult::getSimilarity)
                        .reversed());

        List<CodeChunk> bestChunks = new ArrayList<>();

        for (int i = 0; i < Math.min(limit, results.size()); i++) {
            bestChunks.add(results.get(i).getChunk());
        }

        return bestChunks;
    }

    private double cosineSimilarity(
            List<Double> vectorA, List<Double> vectorB) {

        if (vectorA.size() != vectorB.size() || vectorA.isEmpty()) {
            return 0.0;
        }

        double dotProduct = 0;
        double magnitudeA = 0;
        double magnitudeB = 0;

        for (int i = 0; i < vectorA.size(); i++) {

            dotProduct += vectorA.get(i) * vectorB.get(i);

            magnitudeA += vectorA.get(i) * vectorA.get(i);

            magnitudeB += vectorB.get(i) * vectorB.get(i);
        }

        if (magnitudeA == 0 || magnitudeB == 0) {
            return 0.0;
        }

        return dotProduct /
                (Math.sqrt(magnitudeA) * Math.sqrt(magnitudeB));
    }

    private static class SearchResult {

        private final CodeChunk chunk;
        private final double similarity;

        public SearchResult(CodeChunk chunk, double similarity) {
            this.chunk = chunk;
            this.similarity = similarity;
        }

        public CodeChunk getChunk() {
            return chunk;
        }

        public double getSimilarity() {
            return similarity;
        }
    }
}
