package com.example.ai_service.controller;

import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Lets you look inside the assistant's memory: which conversations exist and what was said.
 */
@RestController
@RequestMapping("/api/ai/conversations")
public class ConversationController {

    private final ChatMemoryRepository chatMemoryRepository;
    private final ChatMemory chatMemory;

    public ConversationController(ChatMemoryRepository chatMemoryRepository, ChatMemory chatMemory) {
        this.chatMemoryRepository = chatMemoryRepository;
        this.chatMemory = chatMemory;
    }

    // all conversation ids stored in MySQL, e.g. "vehicle-1", "razvan-session-1"
    @GetMapping
    public List<String> listConversations() {
        return chatMemoryRepository.findConversationIds();
    }

    // the messages of one conversation, in order, as the model will see them next time
    @GetMapping("/{conversationId}")
    public List<Map<String, String>> history(@PathVariable String conversationId) {
        return chatMemory.get(conversationId).stream()
                .map(m -> Map.of("type", m.getMessageType().name(), "text", m.getText()))
                .toList();
    }

    // forget a conversation: the assistant starts from scratch next time
    @DeleteMapping("/{conversationId}")
    public ResponseEntity<Void> clear(@PathVariable String conversationId) {
        chatMemory.clear(conversationId);
        return ResponseEntity.noContent().build();
    }
}
