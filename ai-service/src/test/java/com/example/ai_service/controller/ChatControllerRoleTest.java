package com.example.ai_service.controller;

import org.springframework.ai.tool.ToolCallbackProvider;
import com.example.ai_service.config.AiConfig;
import com.example.ai_service.config.RagConfig;
import com.example.ai_service.prompt.AssistantRole;
import com.example.ai_service.prompt.ResponseTone;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.ClassPathResource;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Tests the prompt that the ChatController builds, WITHOUT starting Ollama or Qdrant.
 * The ChatModel and the VectorStore are mocks: the model only records the prompt it receives
 * and returns a fixed answer; the vector store returns a fixed chunk.
 */
class ChatControllerRoleTest {

    private ChatModel chatModel;
    private VectorStore vectorStore;
    private ChatController controller;
    private ChatMemory chatMemory;

    @BeforeEach
    void setUp() {
        chatModel = mock(ChatModel.class, withSettings().defaultAnswer(CALLS_REAL_METHODS));
        doReturn(new ChatResponse(List.of(new Generation(new AssistantMessage("test answer")))))
                .when(chatModel).call(any(Prompt.class));

        vectorStore = mock(VectorStore.class);
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(
                Document.builder()
                        .text("Squealing or squeaking when braking\nMost common cause: worn brake pads.")
                        .metadata(Map.of("source", "brake-troubleshooting.md"))
                        .build()));

        ChatClient client = new AiConfig().fleetChatClient(
                ChatClient.builder(chatModel),
                chatMemory = MessageWindowChatMemory.builder().build(),
                new ClassPathResource("prompts/fleet-system.st"));
        controller = new ChatController(client,
                RagConfig.buildRagAdvisor(vectorStore, new ClassPathResource("prompts/rag-augmentation.st")),
                mock(ToolCallbackProvider.class));
    }

    private Prompt sentPrompt() {
        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(captor.capture());
        return captor.getValue();
    }

    @Test
    void roleAndToneAreInjectedIntoSystemPrompt() {
        String answer = controller.chat("test-1", "My brakes are squeaking",
                AssistantRole.FLEET_MANAGER, ResponseTone.CONCISE, false, null, null).answer();

        assertThat(answer).isEqualTo("test answer");
        String system = sentPrompt().getSystemMessage().getText();
        assertThat(system).contains(AssistantRole.FLEET_MANAGER.getDescription());
        assertThat(system).contains(ResponseTone.CONCISE.getInstruction());
        assertThat(system).doesNotContain("{role}", "{tone}");
    }

    @Test
    void differentRoleProducesDifferentSystemPrompt() {
        controller.chat("test-2", "What does the oil warning light mean?",
                AssistantRole.DRIVER, ResponseTone.FORMAL, false, null, null);

        String system = sentPrompt().getSystemMessage().getText();
        assertThat(system).contains(AssistantRole.DRIVER.getDescription());
        assertThat(system).doesNotContain(AssistantRole.MECHANIC.getDescription());
    }

    @Test
    void withDocsTheRetrievedChunkIsAddedToTheUserMessage() {
        controller.chat("test-3", "My brakes are squeaking",
                AssistantRole.MECHANIC, ResponseTone.FRIENDLY, true, null, null);

        String userMessage = sentPrompt().getUserMessage().getText();
        assertThat(userMessage).contains("Most common cause: worn brake pads.");
        assertThat(userMessage).contains("[source: brake-troubleshooting.md]");
        assertThat(userMessage).contains("My brakes are squeaking");
        verify(vectorStore).similaritySearch(any(SearchRequest.class));
    }

    @Test
    void withoutDocsTheVectorStoreIsNeverQueried() {
        controller.chat("test-4", "My brakes are squeaking",
                AssistantRole.MECHANIC, ResponseTone.FRIENDLY, false, null, null);

        assertThat(sentPrompt().getUserMessage().getText())
                .startsWith("My brakes are squeaking")
                .contains("Reply in English");
        verifyNoInteractions(vectorStore);
    }

    @Test
    void vehicleInfoIsPutInSystemPromptOrMarkedUnknown() {
        controller.chat("test-5", "Which oil should I use?",
                AssistantRole.MECHANIC, ResponseTone.FRIENDLY, false, "Volkswagen Golf VI 2010, DIESEL, engine 1.9 TDI", null);
        assertThat(sentPrompt().getSystemMessage().getText())
                .contains("Volkswagen Golf VI 2010, DIESEL, engine 1.9 TDI")
                .contains("Always answer in English");

        assertThat(ChatController.vehicleOrUnknown("  ")).startsWith("unknown");
    }

    @Test
    void englishReminderReachesTheModelButIsNotStoredInMemory() {
        controller.chat("test-6", "Salut, imi scartaie franele",
                AssistantRole.MECHANIC, ResponseTone.FRIENDLY, false, null, null);

        assertThat(sentPrompt().getUserMessage().getText()).contains("Reply in English");
        assertThat(chatMemory.get("test-6").get(0).getText()).isEqualTo("Salut, imi scartaie franele");
    }
}
