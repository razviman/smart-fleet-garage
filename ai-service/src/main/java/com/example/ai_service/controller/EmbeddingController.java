package com.example.ai_service.controller;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ai/embeddings")
public class EmbeddingController {

    private final EmbeddingModel embeddingModel;

    // spring injects the EmbeddingModel bean, which is configured in the application properties
    public EmbeddingController(EmbeddingModel embeddingModel) {
        this.embeddingModel = embeddingModel;
    }

    // 1. test embedding generation for a given text and return the vector representation
    @GetMapping("/inspect")
    public Map<String, Object> inspectEmbedding(
            @RequestParam(value = "text", defaultValue = "worn brake pads") String text) {

        float[] vector = this.embeddingModel.embed(text);

        // keep only the first 10 values so the JSON stays readable
        List<Float> preview = new ArrayList<>();
        for (int i = 0; i < Math.min(vector.length, 10); i++) {
            preview.add(vector[i]);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("originalText", text);
        result.put("vectorDimension", vector.length);
        result.put("first10Values", preview);
        return result;
    }

    // 2. demonstrates semantic search by computing cosine similarity between car concepts
    @GetMapping("/similarity")
    public Map<String, Object> compareAutomotiveConcepts(
            @RequestParam(value = "base", defaultValue = "worn out brake pads") String base,
            @RequestParam(value = "related", defaultValue = "faulty braking system") String related,
            @RequestParam(value = "unrelated", defaultValue = "engine oil and filter change") String unrelated) {

        float[] baseVector = this.embeddingModel.embed(base);
        float[] relatedVector = this.embeddingModel.embed(related);
        float[] unrelatedVector = this.embeddingModel.embed(unrelated);

        double similarityRelated = calculateCosineSimilarity(baseVector, relatedVector);
        double similarityUnrelated = calculateCosineSimilarity(baseVector, unrelatedVector);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("baseTerm", base);
        result.put("relatedTerm", related);
        result.put("relatedSimilarity", Math.round(similarityRelated * 10000.0) / 10000.0);
        result.put("unrelatedTerm", unrelated);
        result.put("unrelatedSimilarity", Math.round(similarityUnrelated * 10000.0) / 10000.0);
        return result;
    }

    // formula: dot product divided by the product of the Euclidean norms
    private double calculateCosineSimilarity(float[] vectorA, float[] vectorB) {
        double dotProduct = 0.0;
        double normA = 0.0;
        double normB = 0.0;

        for (int i = 0; i < vectorA.length; i++) {
            dotProduct += vectorA[i] * vectorB[i];
            normA += Math.pow(vectorA[i], 2);
            normB += Math.pow(vectorB[i], 2);
        }
        return dotProduct / (Math.sqrt(normA) * Math.sqrt(normB));
    }
}