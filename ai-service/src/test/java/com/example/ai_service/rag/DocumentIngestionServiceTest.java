package com.example.ai_service.rag;

import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class DocumentIngestionServiceTest {

    @Test
    void sectionTitleIsPutInFrontOfChunkText() {
        Document chunk = Document.builder()
                .id("chunk-1")
                .text("Engine oil: VW 505.01, 5W-40.")
                .metadata(Map.of("title", "FLT-003 Volkswagen Golf VI 1.9 TDI", "source", "fleet-vehicles.md"))
                .build();

        Document result = DocumentIngestionService.withSectionTitle(chunk);

        assertThat(result.getText()).isEqualTo("FLT-003 Volkswagen Golf VI 1.9 TDI\nEngine oil: VW 505.01, 5W-40.");
        assertThat(result.getId()).isEqualTo("chunk-1");
        assertThat(result.getMetadata()).containsEntry("source", "fleet-vehicles.md");
    }

    @Test
    void chunkWithoutTitleIsLeftUnchanged() {
        Document chunk = Document.builder().text("Some text without a heading.").build();

        assertThat(DocumentIngestionService.withSectionTitle(chunk)).isSameAs(chunk);
    }
}
