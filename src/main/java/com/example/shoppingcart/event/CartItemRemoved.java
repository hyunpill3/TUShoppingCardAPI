package com.example.shoppingcart.event;

public record CartItemRemoved(String productId, int removedQuantity) {
}
