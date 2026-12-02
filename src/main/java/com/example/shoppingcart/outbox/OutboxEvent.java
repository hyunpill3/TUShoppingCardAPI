package com.example.shoppingcart.outbox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * An event stored in the same transaction as the cart change, published later by
 * {@link OutboxPublisher}.
 */
@Entity
@Table(name = "outbox_event",
        indexes = @Index(name = "idx_outbox_event_unpublished", columnList = "published_at, id"))
public class OutboxEvent {

    /** Sequential id: defines publish order. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Consumers deduplicate on this (at-least-once delivery). */
    @Column(nullable = false, unique = true, updatable = false)
    private UUID eventId;

    @Column(nullable = false, length = 50, updatable = false)
    private String eventType;

    @Column(nullable = false, length = 64, updatable = false)
    private String cartId;

    /** Event payload as JSON text. */
    @Lob
    @Column(nullable = false, updatable = false)
    private String payload;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    /** Null until published. */
    private Instant publishedAt;

    protected OutboxEvent() {
        // for JPA
    }

    public OutboxEvent(String eventType, String cartId, String payload) {
        this.eventId = UUID.randomUUID();
        this.eventType = eventType;
        this.cartId = cartId;
        this.payload = payload;
        this.createdAt = Instant.now();
    }

    public void markPublished() {
        this.publishedAt = Instant.now();
    }

    public UUID getEventId() {
        return eventId;
    }

    public String getEventType() {
        return eventType;
    }

    public String getCartId() {
        return cartId;
    }

    public String getPayload() {
        return payload;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }
}
