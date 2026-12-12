package com.example.ai_service.config;

import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;
import org.springframework.ai.rag.generation.augmentation.ContextualQueryAugmenter;
import org.springframework.ai.rag.retrieval.search.VectorStoreDocumentRetriever;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;

import java.util.List;
import java.util.stream.Collectors;

/**
 * The "query time" half of RAG, as one advisor in the ChatClient chain. For every question it:
 *   1. RETRIEVE: embeds the question and asks Qdrant for the most similar chunks
 *   2. AUGMENT:  pastes those chunks into the user message, using prompts/rag-augmentation.st
 *   3. then the LLM GENERATES the answer from the augmented prompt
 */
@Configuration
public class RagConfig {

    // chunks scoring below this are ignored (in our tests: relevant ~0.6-0.8, unrelated ~0.3-0.4)
    static final double SIMILARITY_THRESHOLD = 0.5;
    // at most this many chunks go into the prompt: more context = more tokens and more noise
    static final int TOP_K = 4;

    @Bean
    public RetrievalAugmentationAdvisor ragAdvisor(
            VectorStore vectorStore,
            @Value("classpath:prompts/rag-augmentation.st") Resource augmentationPrompt) {
        return buildRagAdvisor(vectorStore, augmentationPrompt);
    }

    public static RetrievalAugmentationAdvisor buildRagAdvisor(VectorStore vectorStore, Resource augmentationPrompt) {
        VectorStoreDocumentRetriever retriever = VectorStoreDocumentRetriever.builder()
                .vectorStore(vectorStore)
                .similarityThreshold(SIMILARITY_THRESHOLD)
                .topK(TOP_K)
                .build();

        ContextualQueryAugmenter augmenter = ContextualQueryAugmenter.builder()
                .promptTemplate(new PromptTemplate(augmentationPrompt))
                // true: when nothing relevant is found, the question goes to the model unchanged,
                // so small talk and general questions still work. false would make it refuse.
                .allowEmptyContext(true)
                // how the chunks are written into {context}: each one tagged with its file, so the model can cite it
                .documentFormatter(RagConfig::formatDocuments)
                .build();

        return RetrievalAugmentationAdvisor.builder()
                .documentRetriever(retriever)
                .queryAugmenter(augmenter)
                .build();
    }

    static String formatDocuments(List<Document> documents) {
        return documents.stream()
                .map(doc -> "[source: " + doc.getMetadata().get("source") + "]\n" + doc.getText())
                .collect(Collectors.joining("\n\n"));
    }
}
