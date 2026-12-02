package com.example.shoppingcart.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * Aggregate root. All changes to {@link CartItem}s go through this class.
 */
@Entity
@Table(name = "cart")
public class Cart {

    /** Client-supplied cart id (SPEC.md D-4), not generated. */
    @Id
    @Column(length = 64)
    private String id;

    /**
     * Optimistic-lock version (D-5), also published as the event version (D-6).
     * A wrapper type so Spring Data treats a cart with {@code null} version as new.
     */
    @Version
    private Long version;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    /**
     * Touched on every item change. This makes the cart itself dirty, so Hibernate
     * increments {@link #version} even when only child items changed.
     */
    @Column(nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "cart", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("createdAt ASC")
    private List<CartItem> items = new ArrayList<>();

    protected Cart() {
        // for JPA
    }

    public Cart(String id) {
        this.id = id;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public Optional<CartItem> findItem(String productId) {
        return items.stream()
                .filter(item -> item.getProductId().equals(productId))
                .findFirst();
    }

    /**
     * Adds a new line, or increases the quantity of an existing one. An existing
     * line keeps its stored unit price (D-1). Input validation belongs to the caller.
     *
     * @return the new or updated line
     */
    public CartItem addItem(String productId, int quantity, BigDecimal unitPrice) {
        CartItem item = findItem(productId).orElse(null);
        if (item == null) {
            item = new CartItem(this, productId, quantity, unitPrice);
            items.add(item);
        } else {
            item.increaseQuantity(quantity);
        }
        touch();
        return item;
    }

    /**
     * Removes the whole line for the product (A-7).
     *
     * @return the removed line, or empty if the product is not in the cart
     */
    public Optional<CartItem> removeItem(String productId) {
        Optional<CartItem> item = findItem(productId);
        item.ifPresent(found -> {
            items.remove(found);
            touch();
        });
        return item;
    }

    private void touch() {
        this.updatedAt = Instant.now();
    }

    public String getId() {
        return id;
    }

    public Long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public List<CartItem> getItems() {
        return Collections.unmodifiableList(items);
    }
}
