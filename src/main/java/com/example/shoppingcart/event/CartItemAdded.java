package com.example.shoppingcart.event;

import java.math.BigDecimal;

public record CartItemAdded(String productId, int quantityAdded, int resultingQuantity, BigDecimal unitPrice) {
}
