package com.example.ai_service.controller;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.example.ai_service.agent.LoggingToolCallback;
import com.example.ai_service.config.ChatDefaults;
import com.example.ai_service.prompt.AssistantRole;
import com.example.ai_service.prompt.ResponseTone;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/api/ai")
public class ChatController {

    /** The answer plus the tools the agent called to produce it (shown in the UI). */
    public record ChatAnswer(String answer, List<String> toolCalls) {
    }

    private final ChatClient chatClient;
    private final RetrievalAugmentationAdvisor ragAdvisor;
    // the tools published by the fleet-service MCP server
    private final ToolCallbackProvider mcpTools;

    public ChatController(@Qualifier("fleetChatClient") ChatClient chatClient,
                          RetrievalAugmentationAdvisor ragAdvisor,
                          @Qualifier("mcpToolCallbacks") ToolCallbackProvider mcpTools) {
        this.chatClient = chatClient;
        this.ragAdvisor = ragAdvisor;
        this.mcpTools = mcpTools;
    }

    // 1. chat with memory, RAG (useDocs=true) and, for a logged-in user, tools that read and change their fleet data
    @GetMapping("/chat")
    public ChatAnswer chat(
            @RequestHeader(value = "X-Conversation-Id", defaultValue = "razvan-session-1") String conversationId,
            @RequestParam("message") String message,
            @RequestParam(value = "role", defaultValue = "MECHANIC") AssistantRole role,
            @RequestParam(value = "tone", defaultValue = "FRIENDLY") ResponseTone tone,
            @RequestParam(value = "useDocs", defaultValue = "true") boolean useDocs,
            @RequestParam(value = "vehicleInfo", required = false) String vehicleInfo,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {

        List<String> toolCalls = new ArrayList<>();
        ChatClient.ChatClientRequestSpec request = this.chatClient.prompt()
                // fill in the variables of the prompts/fleet-system.st template
                .system(s -> s.param("role", role.getDescription())
                        .param("tone", tone.getInstruction())
                        // tells the model which car the user drives, so it does not guess one from the documents
                        .param("vehicle", vehicleOrUnknown(vehicleInfo))
                        // lets the model turn "next Friday" into a real date for scheduleMaintenance
                        .param("today", LocalDate.now().toString()))
                .user(message)
                .advisors(spec -> {
                    spec.param(ChatMemory.CONVERSATION_ID, conversationId);
                    // the RAG advisor is added per request, so useDocs=false lets you compare answers without it
                    if (useDocs) {
                        spec.advisors(ragAdvisor);
                    }
                });

        // tools only make sense for a logged-in user: the MCP client forwards this user's JWT to fleet-service
        if (authorization != null && authorization.startsWith("Bearer ")) {
            List<ToolCallback> tools = Arrays.stream(mcpTools.getToolCallbacks())
                    .<ToolCallback>map(LoggingToolCallback::new)
                    .toList();
            request = request.toolCallbacks(tools)
                    .toolContext(Map.of(LoggingToolCallback.CALL_LOG, toolCalls));
        }

        return new ChatAnswer(request.call().content(), toolCalls);
    }

    // 1c. the tools the agent got from the fleet-service MCP server (the result of the MCP "tools/list" call)
    @GetMapping("/tools")
    public List<Map<String, String>> tools() {
        return Arrays.stream(mcpTools.getToolCallbacks())
                .map(t -> Map.of("name", t.getToolDefinition().name(),
                        "description", t.getToolDefinition().description()))
                .toList();
    }

    // 1b. one conversation thread per vehicle: everything said about vehicle 7 lives under "vehicle-7"
    @GetMapping("/vehicles/{vehicleId}/chat")
    public ChatAnswer vehicleChat(
            @PathVariable Long vehicleId,
            @RequestParam("message") String message,
            @RequestParam(value = "role", defaultValue = "MECHANIC") AssistantRole role,
            @RequestParam(value = "tone", defaultValue = "FRIENDLY") ResponseTone tone,
            @RequestParam(value = "useDocs", defaultValue = "true") boolean useDocs,
            @RequestParam(value = "vehicleInfo", required = false) String vehicleInfo,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {

        return chat("vehicle-" + vehicleId, message, role, tone, useDocs, vehicleInfo, authorization);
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
                        .param("vehicle", vehicleOrUnknown(vehicleInfo))
                        .param("today", LocalDate.now().toString()))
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