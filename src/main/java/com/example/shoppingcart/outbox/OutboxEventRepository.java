package com.example.shoppingcart.outbox;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

    /** Next batch of unpublished events in publish order (batch size 100, D-8). */
    List<OutboxEvent> findTop100ByPublishedAtIsNullOrderByIdAsc();
}
