package com.soprag.embed;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.soprag.common.ErrorCode;
import com.soprag.config.EmbedProperties;
import com.soprag.exception.BusinessException;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class BgeM3Client {

    @Resource
    private EmbedProperties embedProperties;

    @Resource
    private ObjectMapper objectMapper;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    public boolean available() {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(trimSlash(embedProperties.getUrl()) + "/health"))
                    .timeout(Duration.ofSeconds(5))
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            return response.statusCode() >= 200 && response.statusCode() < 300;
        } catch (Exception e) {
            return false;
        }
    }

    public List<Double> rerank(String query, List<String> passages, int timeoutSeconds) {
        if (passages == null || passages.isEmpty()) {
            return List.of();
        }
        if (!available()) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "BGE-M3 服务未启动，请先运行本地 8081 编码服务");
        }
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("query", query);
            payload.put("passages", passages);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(trimSlash(embedProperties.getUrl()) + "/rerank"))
                    .timeout(Duration.ofSeconds(Math.max(timeoutSeconds, 30)))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload), StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new BusinessException(ErrorCode.OPERATION_ERROR, "Reranker 精排失败");
            }
            JsonNode scores = objectMapper.readTree(response.body()).path("scores");
            if (!scores.isArray() || scores.size() != passages.size()) {
                throw new BusinessException(ErrorCode.OPERATION_ERROR, "Reranker 返回数量不匹配");
            }
            List<Double> result = new ArrayList<>();
            for (JsonNode item : scores) {
                result.add(item.asDouble());
            }
            return result;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "Reranker 精排失败");
        }
    }

    public List<DualEmbedding> embed(List<String> texts) {
        if (texts == null || texts.isEmpty()) {
            return List.of();
        }
        if (!available()) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "BGE-M3 服务未启动，请先运行本地 8081 编码服务");
        }
        List<DualEmbedding> all = new ArrayList<>();
        int batchSize = Math.max(embedProperties.getBatchSize(), 1);
        for (int start = 0; start < texts.size(); start += batchSize) {
            int end = Math.min(start + batchSize, texts.size());
            all.addAll(embedBatch(texts.subList(start, end)));
        }
        return all;
    }

    private List<DualEmbedding> embedBatch(List<String> texts) {
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("texts", texts);
            payload.put("batch_size", embedProperties.getBatchSize());
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(trimSlash(embedProperties.getUrl()) + "/embed"))
                    .timeout(Duration.ofSeconds(Math.max(embedProperties.getTimeoutSeconds(), 30)))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload), StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new BusinessException(ErrorCode.OPERATION_ERROR, "BGE-M3 编码失败");
            }
            JsonNode root = objectMapper.readTree(response.body());
            JsonNode data = root.path("data");
            if (!data.isArray() || data.size() != texts.size()) {
                throw new BusinessException(ErrorCode.OPERATION_ERROR, "BGE-M3 返回数量不匹配");
            }
            List<DualEmbedding> embeddings = new ArrayList<>();
            for (JsonNode item : data) {
                DualEmbedding embedding = new DualEmbedding();
                JsonNode denseNode = item.path("dense");
                if (!denseNode.isArray() || denseNode.size() != embedProperties.getDimensions()) {
                    throw new BusinessException(ErrorCode.OPERATION_ERROR, "BGE-M3 稠密向量维度不是 1024");
                }
                float[] dense = new float[denseNode.size()];
                for (int i = 0; i < denseNode.size(); i++) {
                    dense[i] = (float) denseNode.get(i).asDouble();
                }
                embedding.setDense(dense);
                Map<String, Float> sparse = new LinkedHashMap<>();
                Iterator<Map.Entry<String, JsonNode>> fields = item.path("sparse").fields();
                while (fields.hasNext()) {
                    Map.Entry<String, JsonNode> field = fields.next();
                    sparse.put(field.getKey(), (float) field.getValue().asDouble());
                }
                embedding.setSparse(sparse);
                embeddings.add(embedding);
            }
            return embeddings;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "BGE-M3 编码失败");
        }
    }

    private String trimSlash(String url) {
        if (url.endsWith("/")) {
            return url.substring(0, url.length() - 1);
        }
        return url;
    }
}
