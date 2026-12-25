package com.example.ai_service.config;

import com.example.ai_service.advisor.ResponseLanguageAdvisor;
import com.example.ai_service.advisor.TokenUsageAuditAdvisor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import com.example.ai_service.prompt.AssistantRole;
import com.example.ai_service.prompt.ResponseTone;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.Resource;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class AiConfig {

    @Bean
    public ChatMemory chatMemory(ChatMemoryRepository chatMemoryRepository) {
        // the repository (auto-configured JdbcChatMemoryRepository) decides WHERE messages are stored: MySQL.
        // MessageWindowChatMemory decides WHAT the model sees: only the last 20 messages of a conversation.
        return MessageWindowChatMemory.builder()
                .chatMemoryRepository(chatMemoryRepository)
                .maxMessages(20)
                .build();
    }

    // ChatClient wrapper with the advisors for logging, token audit and memory
    @Bean("fleetChatClient")
    public ChatClient fleetChatClient(ChatClient.Builder builder,
                                      ChatMemory chatMemory,
                                      @Value("classpath:prompts/fleet-system.st") Resource systemPrompt) {
        Advisor loggerAdvisor = new SimpleLoggerAdvisor();
        Advisor memoryAdvisor = MessageChatMemoryAdvisor.builder(chatMemory).build();
        Advisor tokenAuditAdvisor = new TokenUsageAuditAdvisor();

        return builder
                // the system prompt is a template with the {role}, {tone} and {vehicle} variables.
                // These are the defaults; each request can override them with .system(s -> s.param(...))
                .defaultSystem(s -> s.text(systemPrompt)
                        .param("role", AssistantRole.MECHANIC.getDescription())
                        .param("tone", ResponseTone.FRIENDLY.getInstruction())
                        .param("vehicle", ChatDefaults.UNKNOWN_VEHICLE)
                        .param("today", java.time.LocalDate.now().toString()))
                .defaultAdvisors(List.of(loggerAdvisor, memoryAdvisor, tokenAuditAdvisor, new ResponseLanguageAdvisor()))
                .build();
    }
}