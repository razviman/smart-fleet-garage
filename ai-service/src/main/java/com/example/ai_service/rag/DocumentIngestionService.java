package com.example.ai_service.rag;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.markdown.MarkdownDocumentReader;
import org.springframework.ai.reader.markdown.config.MarkdownDocumentReaderConfig;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The "ingestion" half of RAG, also called the ETL pipeline:
 *   Extract   -> read files into Document objects (text + metadata)
 *   Transform -> split them into small chunks
 *   Load      -> embed each chunk and store the vector in Qdrant
 * This runs once per document, NOT on every question.
 */
@Service
public class DocumentIngestionService {

    private static final Logger log = LoggerFactory.getLogger(DocumentIngestionService.class);

    private final VectorStore vectorStore;

    // ~300 tokens per chunk: small enough to be precise, big enough to keep a full section together
    private final TokenTextSplitter splitter = TokenTextSplitter.builder()
            .withChunkSize(300)
            .withMinChunkSizeChars(100)
            .build();

    public DocumentIngestionService(VectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    /** Ingests every Markdown file in src/main/resources/docs. Returns chunks stored per file. */
    public Map<String, Integer> ingestBundledDocs() throws IOException {
        Resource[] files = new PathMatchingResourcePatternResolver().getResources("classpath:docs/*.md");
        Map<String, Integer> result = new java.util.LinkedHashMap<>();
        for (Resource file : files) {
            result.put(file.getFilename(), ingestMarkdown(file));
        }
        return result;
    }

    public int ingestMarkdown(Resource file) {
        String source = file.getFilename();

        // 1. EXTRACT: the Markdown reader creates one Document per section (heading + its text)
        //    and we tag every Document with the file it came from
        MarkdownDocumentReaderConfig config = MarkdownDocumentReaderConfig.builder()
                .withAdditionalMetadata("source", source)
                .build();
        List<Document> sections = new MarkdownDocumentReader(file, config).get();

        // 2. TRANSFORM: split long sections into chunks of ~300 tokens
        List<Document> chunks = splitter.apply(sections).stream()
                .map(DocumentIngestionService::withSectionTitle)
                .toList();

        // 3. LOAD: remove the old chunks of this file (so re-ingesting does not create duplicates),
        //    then add the new ones. vectorStore.add() calls the embedding model for every chunk.
        vectorStore.delete("source == '" + source + "'");
        vectorStore.add(chunks);

        log.info("[RAG INGEST] {}: {} sections -> {} chunks stored in Qdrant", source, sections.size(), chunks.size());
        return chunks.size();
    }

    /**
     * The Markdown reader moves the heading ("FLT-003 Volkswagen Golf VI 1.9 TDI") into the metadata,
     * so the chunk text alone no longer says WHICH car or topic it is about, and a question about
     * "the Golf" cannot match it. Putting the heading back in front of the text fixes that
     * (a technique called "contextual chunk headers").
     */
    static Document withSectionTitle(Document chunk) {
        Object title = chunk.getMetadata().get("title");
        if (title == null || title.toString().isBlank()) {
            return chunk;
        }
        return Document.builder()
                .id(chunk.getId())
                .text(title + "\n" + chunk.getText())
                .metadata(chunk.getMetadata())
                .build();
    }
}
