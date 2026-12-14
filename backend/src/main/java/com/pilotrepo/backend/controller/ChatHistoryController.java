package com.pilotrepo.backend.controller;
import com.pilotrepo.backend.model.ChatMessage;
import com.pilotrepo.backend.repository.ChatRepository;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.*;
import java.util.List;
@RestController
@RequestMapping("/api/history")
public class ChatHistoryController {
    private final ChatRepository chats;
    public ChatHistoryController(ChatRepository chats) {
        this.chats = chats;
    }
    @GetMapping
    public List<ChatMessage> all() {
        return chats.findAll(Sort.by(Sort.Direction.DESC, "id"));
    }
    @PostMapping("/delete")
    public void delete(@RequestBody List<Long> ids) {
        chats.deleteAllById(ids);
    }
    @PostMapping("/clear")
    public void clear() {
        chats.deleteAll();
    }
}