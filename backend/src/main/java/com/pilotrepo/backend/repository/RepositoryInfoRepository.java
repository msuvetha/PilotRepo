
package com.pilotrepo.backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import com.pilotrepo.backend.model.RepositoryInfo;

public interface RepositoryInfoRepository
        extends JpaRepository<RepositoryInfo, Long> {
}
