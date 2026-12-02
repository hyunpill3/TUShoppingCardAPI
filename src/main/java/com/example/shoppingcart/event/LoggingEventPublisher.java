package com.example.shoppingcart.event;

import com.example.shoppingcart.outbox.OutboxEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class LoggingEventPublisher implements EventPublisher {

    private static final Logger log = LoggerFactory.getLogger(LoggingEventPublisher.class);

    @Override
    public void publish(OutboxEvent event) {
        log.info("Event published: type={} eventId={} cartId={} occurredAt={} payload={}",
                event.getEventType(), event.getEventId(), event.getCartId(),
                event.getCreatedAt(), event.getPayload());
    }
}
