package com.example.shoppingcart.outbox;

import com.example.shoppingcart.event.EventPublisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Relays stored events to the {@link EventPublisher}. At-least-once: a crash after
 * publishing but before commit republishes the event on the next run.
 */
@Component
public class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);

    private final OutboxEventRepository repository;
    private final EventPublisher eventPublisher;

    public OutboxPublisher(OutboxEventRepository repository, EventPublisher eventPublisher) {
        this.repository = repository;
        this.eventPublisher = eventPublisher;
    }

    @Scheduled(fixedDelay = 1000)
    @Transactional
    public void publishPending() {
        for (OutboxEvent event : repository.findTop100ByPublishedAtIsNullOrderByIdAsc()) {
            try {
                eventPublisher.publish(event);
            } catch (RuntimeException e) {
                // Stop the batch to keep order; this and later events are retried next run (D-8).
                log.warn("Publishing event {} failed, retrying later", event.getEventId(), e);
                return;
            }
            event.markPublished();
        }
    }
}
