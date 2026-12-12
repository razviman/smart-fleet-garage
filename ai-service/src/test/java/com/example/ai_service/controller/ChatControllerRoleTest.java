package com.example.ai_service.controller;

import com.example.ai_service.config.AiConfig;
import com.example.ai_service.prompt.AssistantRole;
import com.example.ai_service.prompt.ResponseTone;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.core.io.ClassPathResource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Checks that the chosen role and tone end up in the system prompt, WITHOUT starting Ollama.
 * Instead of the real model we use a mock ChatModel that only records
 * the prompt it receives and returns a fixed answer.
 */
class ChatControllerRoleTest {

    private ChatModel chatModel;
    private ChatController controller;

    @BeforeEach
    void setUp() {
        chatModel = mock(ChatModel.class, withSettings().defaultAnswer(CALLS_REAL_METHODS));
        doReturn(new ChatResponse(List.of(new Generation(new AssistantMessage("test answer")))))
                .when(chatModel).call(any(Prompt.class));

        ChatClient client = new AiConfig().fleetChatClient(
                ChatClient.builder(chatModel),
                MessageWindowChatMemory.builder().build(),
                new ClassPathResource("prompts/fleet-system.st"));
        controller = new ChatController(client);
    }

    private String sentSystemPrompt() {
        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(captor.capture());
        return captor.getValue().getSystemMessage().getText();
    }

    @Test
    void roleAndToneAreInjectedIntoSystemPrompt() {
        String answer = controller.chat("test-1", "My brakes are squeaking",
                AssistantRole.FLEET_MANAGER, ResponseTone.CONCISE);

        assertThat(answer).isEqualTo("test answer");
        String system = sentSystemPrompt();
        assertThat(system).contains(AssistantRole.FLEET_MANAGER.getDescription());
        assertThat(system).contains(ResponseTone.CONCISE.getInstruction());
        assertThat(system).doesNotContain("{role}", "{tone}");
    }

    @Test
    void differentRoleProducesDifferentSystemPrompt() {
        controller.chat("test-2", "What does the oil warning light mean?",
                AssistantRole.DRIVER, ResponseTone.FORMAL);

        String system = sentSystemPrompt();
        assertThat(system).contains(AssistantRole.DRIVER.getDescription());
        assertThat(system).doesNotContain(AssistantRole.MECHANIC.getDescription());
    }
}
