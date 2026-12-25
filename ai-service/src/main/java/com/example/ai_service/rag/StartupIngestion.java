package com.example.ai_service.rag;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * On a fresh machine (for example the presentation laptop) Qdrant starts empty.
 * When the app is ready, this checks for stored chunks and ingests the bundled documents if there are none,
 * so the RAG chat works without pressing "Ingest documents" first.
 */
@Component
public class StartupIngestion {

    private static final Logger log = LoggerFactory.getLogger(StartupIngestion.class);

    private final VectorStore vectorStore;
    private final DocumentIngestionService ingestionService;

    public StartupIngestion(VectorStore vectorStore, DocumentIngestionService ingestionService) {
        this.vectorStore = vectorStore;
        this.ingestionService = ingestionService;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void ingestIfEmpty() {
        try {
            boolean empty = vectorStore.similaritySearch(SearchRequest.builder().query("vehicle").topK(1).build()).isEmpty();
            if (empty) {
                log.info("[RAG INGEST] Qdrant collection is empty, ingesting the bundled documents");
                ingestionService.ingestBundledDocs();
            }
        } catch (Exception e) {
            // never stop the app because of this: the documents can still be ingested from the UI
            log.warn("[RAG INGEST] Startup ingestion skipped: {}", e.getMessage());
        }
    }
}
