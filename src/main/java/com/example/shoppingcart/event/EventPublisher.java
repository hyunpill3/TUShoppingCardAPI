package com.example.shoppingcart.event;

import com.example.shoppingcart.outbox.OutboxEvent;

/**
 * Delivers an event to downstream consumers. Swap the implementation for Kafka,
 * RabbitMQ, etc. Must throw if delivery fails, so the event is retried.
 */
public interface EventPublisher {

    void publish(OutboxEvent event);
}
