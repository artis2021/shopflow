package com.shopflow.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Drains unpublished outbox events on a fixed schedule and marks them published.
 *
 * <p>In a real system the publish step would hand the event to a broker such as
 * Kafka. Here it logs and marks the row, which is enough to demonstrate the
 * pattern and to test that each state change yields exactly one event that is
 * eventually published. Marking happens in the same transaction as the read so a
 * crash mid-batch leaves rows unpublished for the next run (at-least-once).
 */
@Component
public class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);
    private static final int BATCH_SIZE = 100;

    private final OutboxRepository repository;

    public OutboxPublisher(OutboxRepository repository) {
        this.repository = repository;
    }

    @Scheduled(fixedDelayString = "${shopflow.outbox.poll-interval-ms:1000}")
    @Transactional
    public void publishPending() {
        List<OutboxEvent> pending = repository.findByPublishedAtIsNullOrderByIdAsc(Limit.of(BATCH_SIZE));
        if (pending.isEmpty()) {
            return;
        }
        for (OutboxEvent event : pending) {
            log.info("Publishing outbox event id={} type={} aggregateId={}",
                    event.getId(), event.getEventType(), event.getAggregateId());
            event.markPublished();
        }
        repository.saveAll(pending);
    }
}
