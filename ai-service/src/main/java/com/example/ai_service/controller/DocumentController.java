package com.example.ai_service.controller;

import com.example.ai_service.rag.DocumentIngestionService;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ai/documents")
public class DocumentController {

    private final DocumentIngestionService ingestionService;
    private final VectorStore vectorStore;

    public DocumentController(DocumentIngestionService ingestionService, VectorStore vectorStore) {
        this.ingestionService = ingestionService;
        this.vectorStore = vectorStore;
    }

    // loads the bundled fleet documents (resources/docs/*.md) into Qdrant
    @PostMapping("/ingest")
    public Map<String, Integer> ingest() throws IOException {
        return ingestionService.ingestBundledDocs();
    }

    // the "retrieval" half of RAG on its own, without the LLM:
    // embeds the query and returns the most similar chunks with their similarity score
    @GetMapping("/search")
    public List<Map<String, Object>> search(
            @RequestParam("query") String query,
            @RequestParam(value = "topK", defaultValue = "4") int topK,
            @RequestParam(value = "threshold", defaultValue = "0.0") double threshold) {

        SearchRequest request = SearchRequest.builder()
                .query(query)
                .topK(topK)
                .similarityThreshold(threshold)
                .build();

        return vectorStore.similaritySearch(request).stream()
                .map(DocumentController::toView)
                .toList();
    }

    private static Map<String, Object> toView(Document doc) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("score", doc.getScore() == null ? null : Math.round(doc.getScore() * 1000.0) / 1000.0);
        view.put("source", doc.getMetadata().get("source"));
        view.put("text", doc.getText());
        return view;
    }
}
