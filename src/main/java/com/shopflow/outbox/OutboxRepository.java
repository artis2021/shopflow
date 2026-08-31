package com.shopflow.outbox;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OutboxRepository extends JpaRepository<OutboxEvent, Long> {

    /** Oldest-first batch of events not yet published, for the poller to drain. */
    List<OutboxEvent> findByPublishedAtIsNullOrderByIdAsc(Limit limit);

    long countByPublishedAtIsNull();

    long countByAggregateIdAndEventType(Long aggregateId, String eventType);
}
