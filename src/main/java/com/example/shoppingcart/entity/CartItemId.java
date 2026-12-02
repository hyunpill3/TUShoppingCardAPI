package com.example.shoppingcart.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.io.Serializable;

/** Composite key: one row per product per cart. */
@Embeddable
public record CartItemId(
        @Column(name = "cart_id", length = 64) String cartId,
        @Column(name = "product_id", length = 64) String productId) implements Serializable {
}
