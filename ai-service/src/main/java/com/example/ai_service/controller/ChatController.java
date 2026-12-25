package com.example.ai_service.controller;

import java.util.UUID;

import com.example.ai_service.config.ChatDefaults;
import com.example.ai_service.prompt.AssistantRole;
import com.example.ai_service.prompt.ResponseTone;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/api/ai")
public class ChatController {

    private final ChatClient chatClient;
    private final RetrievalAugmentationAdvisor ragAdvisor;

    public ChatController(@Qualifier("fleetChatClient") ChatClient chatClient,
                          RetrievalAugmentationAdvisor ragAdvisor) {
        this.chatClient = chatClient;
        this.ragAdvisor = ragAdvisor;
    }

    // 1. chat with conversation memory and, when useDocs=true, answers grounded in the fleet documents (RAG)
    @GetMapping("/chat")
    public String chat(
            @RequestHeader(value = "X-Conversation-Id", defaultValue = "razvan-session-1") String conversationId,
            @RequestParam("message") String message,
            @RequestParam(value = "role", defaultValue = "MECHANIC") AssistantRole role,
            @RequestParam(value = "tone", defaultValue = "FRIENDLY") ResponseTone tone,
            @RequestParam(value = "useDocs", defaultValue = "true") boolean useDocs,
            @RequestParam(value = "vehicleInfo", required = false) String vehicleInfo) {

        return this.chatClient.prompt()
                // fill in the variables of the prompts/fleet-system.st template
                .system(s -> s.param("role", role.getDescription())
                        .param("tone", tone.getInstruction())
                        // tells the model which car the user drives, so it does not guess one from the documents
                        .param("vehicle", vehicleOrUnknown(vehicleInfo)))
                .user(message)
                .advisors(spec -> {
                    spec.param(ChatMemory.CONVERSATION_ID, conversationId);
                    // the RAG advisor is added per request, so useDocs=false lets you compare answers without it
                    if (useDocs) {
                        spec.advisors(ragAdvisor);
                    }
                })
                .call()
                .content();
    }

    // 1b. one conversation thread per vehicle: everything said about vehicle 7 lives under "vehicle-7"
    @GetMapping("/vehicles/{vehicleId}/chat")
    public String vehicleChat(
            @PathVariable Long vehicleId,
            @RequestParam("message") String message,
            @RequestParam(value = "role", defaultValue = "MECHANIC") AssistantRole role,
            @RequestParam(value = "tone", defaultValue = "FRIENDLY") ResponseTone tone,
            @RequestParam(value = "useDocs", defaultValue = "true") boolean useDocs,
            @RequestParam(value = "vehicleInfo", required = false) String vehicleInfo) {

        return chat("vehicle-" + vehicleId, message, role, tone, useDocs, vehicleInfo);
    }

    // 2. streaming chat: sends the answer piece by piece while the model generates it
    @GetMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> streamChat(
            @RequestHeader(value = "X-Conversation-Id", defaultValue = "razvan-session-1") String conversationId,
            @RequestParam("message") String message,
            @RequestParam(value = "role", defaultValue = "MECHANIC") AssistantRole role,
            @RequestParam(value = "tone", defaultValue = "FRIENDLY") ResponseTone tone,
            @RequestParam(value = "useDocs", defaultValue = "true") boolean useDocs,
            @RequestParam(value = "vehicleInfo", required = false) String vehicleInfo) {

        return this.chatClient.prompt()
                .system(s -> s.param("role", role.getDescription())
                        .param("tone", tone.getInstruction())
                        // tells the model which car the user drives, so it does not guess one from the documents
                        .param("vehicle", vehicleOrUnknown(vehicleInfo)))
                .user(message)
                .advisors(spec -> {
                    spec.param(ChatMemory.CONVERSATION_ID, conversationId);
                    if (useDocs) {
                        spec.advisors(ragAdvisor);
                    }
                })
                .stream()
                .content();
    }

    static String vehicleOrUnknown(String vehicleInfo) {
        return (vehicleInfo == null || vehicleInfo.isBlank()) ? ChatDefaults.UNKNOWN_VEHICLE : vehicleInfo.trim();
    }

    // 3. temperature test: shows how sampling settings change the answers
    @GetMapping("/chat/temperature-test")
    public String testTemperature(
            @RequestParam("symptom") String symptom,
            @RequestParam(value = "creative", defaultValue = "false") boolean creative) {

        // Temperature 0.1 + Top-P 0.2 -> creative = false -> conservative, less varied answers
        // Temperature 0.9 + Top-P 0.9 -> creative = true -> more creative, varied and less predictable answers
        OllamaChatOptions.Builder options = creative
                ? OllamaChatOptions.builder().temperature(0.9).topP(0.9)
                : OllamaChatOptions.builder().temperature(0.1).topP(0.2);
        return this.chatClient.prompt()
                .options(options)
                .advisors(spec -> spec.param(ChatMemory.CONVERSATION_ID, UUID.randomUUID().toString())) // a fresh session for every test
                .user("Briefly list 3 possible causes for the following car symptom: " + symptom)
                .call()
                .content();
    }
}