package com.pilotrepo.backend.controller;

import jakarta.persistence.EntityManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
public class RepositoryDeleteController {
    private final EntityManager db;

    public RepositoryDeleteController(EntityManager db) {
        this.db = db;
    }

    @PostMapping("/api/repositories/delete")
    @Transactional
    public void delete(@RequestBody Map<String, String> request) {
        for (String entity : List.of("ChatMessage", "CodeChunk", "RepositoryInfo")) {
            db.createQuery("delete from " + entity + " e where e.repoUrl = :url")
                    .setParameter("url", request.get("repoUrl"))
                    .executeUpdate();
        }
    }
}