
package com.pilotrepo.backend.service;

import org.springframework.stereotype.Service;
import com.pilotrepo.backend.model.RepositoryInfo;
import com.pilotrepo.backend.repository.RepositoryInfoRepository;
import java.util.List;

@Service
public class RepositoryService {

    private final RepositoryInfoRepository repository;

    public RepositoryService(RepositoryInfoRepository repository) {
        this.repository = repository;
    }

    public RepositoryInfo saveRepository(RepositoryInfo repo) {
        return repository.save(repo);
    }

    public List<RepositoryInfo> getAllRepositories() {
        return repository.findAll();
    }
}
