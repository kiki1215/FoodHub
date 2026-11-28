package com.foodhub.order.service;

import com.foodhub.order.entity.OrderItem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

@Service
public class AiClient {

    private static final Logger log = LoggerFactory.getLogger(AiClient.class);

    private final RestClient aiRestClient;

    public AiClient(RestClient aiRestClient) {
        this.aiRestClient = aiRestClient;
    }

    public void recordPurchaseInteractions(Long userId, List<OrderItem> orderItems) {
        if (userId == null || orderItems == null || orderItems.isEmpty()) {
            return;
        }
        try {
            List<Map<String, Object>> batchItems = orderItems.stream()
                    .map(item -> Map.<String, Object>of(
                            "userId", userId,
                            "productId", item.getProductId(),
                            "eventType", "PURCHASE",
                            "quantity", Math.max(1, item.getQuantity())
                    ))
                    .toList();

            aiRestClient.post()
                    .uri("/internal/ai/interactions/batch")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("items", batchItems))
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ex) {
            log.warn("Không thể đồng bộ sự kiện PURCHASE sang AI Service cho userId={} (bỏ qua an toàn): {}",
                    userId, ex.getMessage());
        }
    }
}
