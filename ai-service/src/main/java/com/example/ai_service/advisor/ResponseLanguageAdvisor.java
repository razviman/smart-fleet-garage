package com.example.ai_service.advisor;

import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.AdvisorChain;
import org.springframework.ai.chat.client.advisor.api.BaseAdvisor;
import org.springframework.core.Ordered;

/**
 * Small models follow the language of the user's message more than the system prompt:
 * a question in Romanian gets a Romanian answer even when the system prompt says "English".
 * Instructions placed right next to the question weigh more, so this advisor appends a short
 * reminder to the user message just before the call to the model.
 *
 * Its order is close to LOWEST_PRECEDENCE, so it runs AFTER the memory advisor (which has already
 * saved the original question) and after RAG: the reminder reaches the model but is never stored.
 */
public class ResponseLanguageAdvisor implements BaseAdvisor {

    static final String REMINDER = "\n\n(Reply in English, whatever language the question is written in.)";

    @Override
    public ChatClientRequest before(ChatClientRequest request, AdvisorChain chain) {
        return request.mutate()
                .prompt(request.prompt().augmentUserMessage(
                        user -> user.mutate().text(user.getText() + REMINDER).build()))
                .build();
    }

    @Override
    public ChatClientResponse after(ChatClientResponse response, AdvisorChain chain) {
        return response;
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE - 1000;
    }
}
