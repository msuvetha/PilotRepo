
package com.pilotrepo.backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.pilotrepo.backend.model.CodeChunk;

public interface CodeChunkRepository extends JpaRepository<CodeChunk, Long> {

    List<CodeChunk> findByRepoUrl(String repoUrl);

    void deleteByRepoUrl(String repoUrl);
}
