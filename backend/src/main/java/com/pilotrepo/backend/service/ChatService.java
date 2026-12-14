
package com.pilotrepo.backend.service;

import org.springframework.stereotype.Service;
import com.pilotrepo.backend.model.ChatMessage;
import com.pilotrepo.backend.repository.ChatRepository;
import java.util.List;

@Service
public class ChatService {

    private final ChatRepository chatRepository;

    public ChatService(ChatRepository chatRepository) {
        this.chatRepository = chatRepository;
    }

    public ChatMessage saveMessage(ChatMessage message) {
        return chatRepository.save(message);
    }

    public List<ChatMessage> getChatHistory(String repoUrl) {
        return chatRepository.findByRepoUrl(repoUrl);
    }
}
