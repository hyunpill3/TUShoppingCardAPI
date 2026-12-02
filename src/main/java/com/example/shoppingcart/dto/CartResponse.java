package com.example.shoppingcart.dto;

import com.example.shoppingcart.entity.CartItem;

import java.math.BigDecimal;
import java.util.List;

public record CartResponse(String cartId, List<Item> items, BigDecimal total) {

    public record Item(String productId, int quantity, BigDecimal unitPrice, BigDecimal lineTotal) {
    }

    public static CartResponse from(String cartId, List<CartItem> cartItems) {
        List<Item> items = cartItems.stream()
                .map(i -> new Item(i.getProductId(), i.getQuantity(), i.getUnitPrice(), i.getLineTotal()))
                .toList();
        BigDecimal total = items.stream()
                .map(Item::lineTotal)
                .reduce(new BigDecimal("0.00"), BigDecimal::add);
        return new CartResponse(cartId, items, total);
    }
}
