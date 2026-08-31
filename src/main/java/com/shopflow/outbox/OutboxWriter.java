package com.shopflow.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Records outbox events. Callers invoke this from inside their business
 * transaction so the event row commits atomically with the state change.
 */
@Component
public class OutboxWriter {

    private final OutboxRepository repository;
    private final ObjectMapper objectMapper;

    public OutboxWriter(OutboxRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    /** Records one order lifecycle event with a small JSON payload. */
    public void recordOrderEvent(String eventType, Long orderId, Map<String, ?> payload) {
        repository.save(new OutboxEvent(
                OutboxEventType.AGGREGATE_ORDER, orderId, eventType, toJson(payload)));
    }

    private String toJson(Map<String, ?> payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            // Payloads are plain maps of scalars; this should never happen.
            throw new IllegalStateException("Failed to serialize outbox payload", e);
        }
    }
}
