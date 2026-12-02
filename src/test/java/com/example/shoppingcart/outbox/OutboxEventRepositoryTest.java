package com.example.shoppingcart.outbox;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class OutboxEventRepositoryTest {

    @Autowired
    private TestEntityManager em;

    @Autowired
    private OutboxEventRepository repository;

    @Test
    void findsOnlyUnpublishedEventsInInsertionOrder() {
        OutboxEvent first = repository.save(event(0));
        OutboxEvent published = repository.save(event(1));
        OutboxEvent third = repository.save(event(2));
        published.markPublished(Instant.now());
        em.flush();
        em.clear();

        List<OutboxEvent> batch = repository.findTop100ByPublishedAtIsNullOrderByIdAsc();

        assertThat(batch).extracting(OutboxEvent::getEventId)
                .containsExactly(first.getEventId(), third.getEventId());
        assertThat(batch.get(0).getPayload()).isEqualTo("{\"productId\":\"sku-1\"}");
        assertThat(batch.get(0).getCreatedAt()).isNotNull();
        assertThat(batch.get(0).isPublished()).isFalse();
    }

    private static OutboxEvent event(long version) {
        return new OutboxEvent("CartItemAdded", "cart-1", version, "{\"productId\":\"sku-1\"}");
    }
}
