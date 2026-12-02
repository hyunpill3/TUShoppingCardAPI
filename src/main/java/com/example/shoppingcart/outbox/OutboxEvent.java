package com.example.shoppingcart.outbox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

/**
 * An event waiting to be (or already) published. Written in the same transaction
 * as the cart change; read by the outbox publisher. Append-only apart from
 * {@link #markPublished(Instant)}.
 */
@Entity
@Table(
        name = "outbox_event",
        uniqueConstraints = @UniqueConstraint(name = "uk_outbox_event_event_id", columnNames = "event_id"),
        indexes = @Index(name = "idx_outbox_event_unpublished", columnList = "published_at, id"))
public class OutboxEvent {

    /** Sequential id; defines publish order (SPEC.md section 7). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Public event id; consumers deduplicate on it. */
    @Column(name = "event_id", nullable = false, updatable = false)
    private UUID eventId;

    @Column(name = "event_type", nullable = false, length = 50, updatable = false)
    private String eventType;

    @Column(name = "cart_id", nullable = false, length = 64, updatable = false)
    private String cartId;

    /** Cart version after the change (D-6). */
    @Column(name = "cart_version", nullable = false, updatable = false)
    private long cartVersion;

    /** Type-specific payload as JSON text. */
    @Lob
    @Column(nullable = false, updatable = false)
    private String payload;

    /** When the change happened; published as the envelope's occurredAt. */
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Null until published. */
    @Column(name = "published_at")
    private Instant publishedAt;

    protected OutboxEvent() {
        // for JPA
    }

    public OutboxEvent(String eventType, String cartId, long cartVersion, String payload) {
        this.eventId = UUID.randomUUID();
        this.eventType = eventType;
        this.cartId = cartId;
        this.cartVersion = cartVersion;
        this.payload = payload;
        this.createdAt = Instant.now();
    }

    public void markPublished(Instant when) {
        this.publishedAt = when;
    }

    public boolean isPublished() {
        return publishedAt != null;
    }

    public Long getId() {
        return id;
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

    public long getCartVersion() {
        return cartVersion;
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
