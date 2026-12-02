package com.example.shoppingcart.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

/**
 * One product line in a cart. A cart has no row of its own: it exists while it has items.
 */
@Entity
@Table(name = "cart_item")
public class CartItem {

    @EmbeddedId
    private CartItemId id;

    /** Optimistic lock: concurrent updates of the same line fail with 409 (D-5). */
    @Version
    private Long version;

    @Column(nullable = false)
    private int quantity;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal unitPrice;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected CartItem() {
        // for JPA
    }

    public CartItem(String cartId, String productId, int quantity, BigDecimal unitPrice) {
        this.id = new CartItemId(cartId, productId);
        this.quantity = quantity;
        // Validated to at most 2 decimals, so this never rounds.
        this.unitPrice = unitPrice.setScale(2, RoundingMode.UNNECESSARY);
        this.createdAt = Instant.now();
    }

    public void increaseQuantity(int amount) {
        this.quantity = Math.addExact(this.quantity, amount);
    }

    public BigDecimal getLineTotal() {
        return unitPrice.multiply(BigDecimal.valueOf(quantity));
    }

    public String getCartId() {
        return id.cartId();
    }

    public String getProductId() {
        return id.productId();
    }

    public int getQuantity() {
        return quantity;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }
}
