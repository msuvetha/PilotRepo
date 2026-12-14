
package com.pilotrepo.backend.service;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

@Service
public class GitHubService {

    private final HttpClient httpClient = HttpClient.newHttpClient();
    private final ObjectMapper objectMapper = new ObjectMapper();

    public List<Map<String, String>> fetchRepositoryFiles(String repoUrl)
            throws Exception {

        URI repositoryUri = URI.create(repoUrl.trim());

        if (!"github.com".equalsIgnoreCase(repositoryUri.getHost())) {
            throw new IllegalArgumentException(
                    "Please provide a valid GitHub repository URL");
        }

        String[] parts = repositoryUri.getPath()
                .replaceAll("^/|/$", "")
                .split("/");

        if (parts.length < 2) {
            throw new IllegalArgumentException(
                    "Invalid GitHub repository URL");
        }

        String owner = parts[0];
        String repo = parts[1].replaceAll("\\.git$", "");

        String repoApiUrl = "https://api.github.com/repos/"
                + encode(owner) + "/" + encode(repo);

        HttpRequest repoRequest = HttpRequest.newBuilder()
                .uri(URI.create(repoApiUrl))
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "PilotRepo")
                .GET()
                .build();

        HttpResponse<String> repoResponse = httpClient.send(
                repoRequest, HttpResponse.BodyHandlers.ofString());

        if (repoResponse.statusCode() != 200) {
            throw new RuntimeException(
                    "GitHub repository request failed: "
                    + repoResponse.statusCode()
                    + " - " + repoResponse.body());
        }

        JsonNode repoData = objectMapper.readTree(repoResponse.body());

        String branch = repoData.get("default_branch").asText();

        String treeApiUrl = "https://api.github.com/repos/"
                + encode(owner) + "/" + encode(repo)
                + "/git/trees/" + encodePath(branch)
                + "?recursive=1";

        HttpRequest treeRequest = HttpRequest.newBuilder()
                .uri(URI.create(treeApiUrl))
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "PilotRepo")
                .GET()
                .build();

        HttpResponse<String> treeResponse = httpClient.send(
                treeRequest, HttpResponse.BodyHandlers.ofString());

        if (treeResponse.statusCode() != 200) {
            throw new RuntimeException(
                    "GitHub file tree request failed: "
                    + treeResponse.statusCode()
                    + " - " + treeResponse.body());
        }

        JsonNode treeData = objectMapper.readTree(treeResponse.body());

        if (treeData.path("truncated").asBoolean()) {
            throw new RuntimeException(
                    "Repository is too large to fetch using one file-tree request");
        }

        JsonNode files = treeData.get("tree");

        List<Map<String, String>> repositoryFiles = new ArrayList<>();

        if (files == null || !files.isArray()) {
            return repositoryFiles;
        }

        for (JsonNode file : files) {

            if (!"blob".equals(file.path("type").asText())) {
                continue;
            }

            String path = file.path("path").asText();
            long size = file.path("size").asLong(0);

            if (size == 0 || size > 100000) {
                continue;
            }

            if (!isSupportedFile(path)) {
                continue;
            }

            String rawUrl = "https://raw.githubusercontent.com/"
                    + encode(owner) + "/" + encode(repo)
                    + "/" + encodePath(branch)
                    + "/" + encodePath(path);

            HttpRequest fileRequest = HttpRequest.newBuilder()
                    .uri(URI.create(rawUrl))
                    .header("User-Agent", "PilotRepo")
                    .GET()
                    .build();

            HttpResponse<String> fileResponse = httpClient.send(
                    fileRequest, HttpResponse.BodyHandlers.ofString());

            if (fileResponse.statusCode() != 200) {
                throw new RuntimeException("Could not download " + path);
            }
            {

                Map<String, String> fileData = new HashMap<>();

                fileData.put("path", path);
                fileData.put("content", fileResponse.body());

                repositoryFiles.add(fileData);
            }
        }

        System.out.println("TOTAL SUPPORTED FILES: "
                + repositoryFiles.size());

        return repositoryFiles;
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8)
                .replace("+", "%20");
    }

    private String encodePath(String path) {
        String[] segments = path.split("/");
        List<String> encodedSegments = new ArrayList<>();

        for (String segment : segments) {
            encodedSegments.add(encode(segment));
        }

        return String.join("/", encodedSegments);
    }

    private boolean isSupportedFile(String path) {

        String lowerPath = path.toLowerCase();
        String fileName = lowerPath.substring(
                lowerPath.lastIndexOf("/") + 1);

        return lowerPath.endsWith(".java")
                || lowerPath.endsWith(".js")
                || lowerPath.endsWith(".jsx")
                || lowerPath.endsWith(".ts")
                || lowerPath.endsWith(".tsx")
                || lowerPath.endsWith(".py")
                || lowerPath.endsWith(".html")
                || lowerPath.endsWith(".css")
                || lowerPath.endsWith(".xml")
                || lowerPath.endsWith(".json")
                || lowerPath.endsWith(".md")
                || lowerPath.endsWith(".sql")
                || lowerPath.endsWith(".yml")
                || lowerPath.endsWith(".yaml")
                || lowerPath.endsWith(".properties")
                || fileName.equals("readme")
                || fileName.equals("license")
                || fileName.equals("dockerfile")
                || fileName.equals("makefile")
                || fileName.equals(".gitignore");
    }
}
