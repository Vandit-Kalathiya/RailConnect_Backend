package com.railconnect.simulation_service.ai.config;

import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.embedding.EmbeddingResponseMetadata;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

@Configuration
public class SpringAiConfig {

    private static final int DIMENSION = 128;

    @Bean
    @ConditionalOnMissingBean(EmbeddingModel.class)
    public EmbeddingModel embeddingModel() {
        return new LocalSemanticEmbeddingModel();
    }

    public static class LocalSemanticEmbeddingModel implements EmbeddingModel {

        @Override
        public EmbeddingResponse call(EmbeddingRequest request) {
            List<Embedding> embeddings = new ArrayList<>();
            List<String> instructions = request.getInstructions();
            for (int i = 0; i < instructions.size(); i++) {
                float[] vec = embed(instructions.get(i));
                embeddings.add(new Embedding(vec, i));
            }
            return new EmbeddingResponse(embeddings, new EmbeddingResponseMetadata());
        }

        @Override
        public float[] embed(Document document) {
            return embed(document.getText());
        }

        @Override
        public float[] embed(String text) {
            float[] vec = new float[DIMENSION];
            if (text == null || text.isEmpty()) {
                return vec;
            }

            String[] tokens = text.toLowerCase().split("\\W+");
            for (String token : tokens) {
                if (token.isEmpty()) continue;
                int hash = Math.abs(token.hashCode());
                int idx = hash % DIMENSION;
                vec[idx] += 1.0f;

                for (int i = 0; i < token.length() - 1; i++) {
                    int biHash = Math.abs((token.charAt(i) * 31 + token.charAt(i + 1)));
                    vec[biHash % DIMENSION] += 0.5f;
                }
            }

            double norm = 0.0;
            for (float v : vec) {
                norm += v * v;
            }
            if (norm > 0) {
                float invNorm = (float) (1.0 / Math.sqrt(norm));
                for (int i = 0; i < DIMENSION; i++) {
                    vec[i] *= invNorm;
                }
            }

            return vec;
        }

        @Override
        public int dimensions() {
            return DIMENSION;
        }
    }
}
