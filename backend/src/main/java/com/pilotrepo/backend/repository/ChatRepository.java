
package com.pilotrepo.backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import com.pilotrepo.backend.model.ChatMessage;
import java.util.List;

public interface ChatRepository
        extends JpaRepository<ChatMessage, Long> {

    List<ChatMessage> findByRepoUrl(String repoUrl);
}
