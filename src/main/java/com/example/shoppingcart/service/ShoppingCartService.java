package com.example.shoppingcart.service;

import com.example.shoppingcart.entity.CartItem;
import com.example.shoppingcart.entity.CartItemId;
import com.example.shoppingcart.event.CartItemAdded;
import com.example.shoppingcart.event.CartItemRemoved;
import com.example.shoppingcart.outbox.OutboxEvent;
import com.example.shoppingcart.outbox.OutboxEventRepository;
import com.example.shoppingcart.repository.CartItemRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;

/**
 * Cart business rules. Every change and its outbox event are written in one transaction.
 */
@Service
public class ShoppingCartService {

    static final int MAX_QUANTITY = 1000;

    private final CartItemRepository items;
    private final OutboxEventRepository outbox;
    private final ObjectMapper objectMapper;

    public ShoppingCartService(CartItemRepository items, OutboxEventRepository outbox, ObjectMapper objectMapper) {
        this.items = items;
        this.outbox = outbox;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public List<CartItem> listItems(String cartId) {
        return items.findByCartId(cartId);
    }

    /**
     * Adds a product or increases its quantity. An existing line keeps its price (D-1).
     *
     * @return all items in the cart after the change
     */
    @Transactional
    public List<CartItem> addItem(String cartId, String productId, int quantity, BigDecimal unitPrice) {
        CartItem item = items.findById(new CartItemId(cartId, productId)).orElse(null);
        if (item == null) {
            item = items.save(new CartItem(cartId, productId, quantity, unitPrice));
        } else {
            if (item.getQuantity() + quantity > MAX_QUANTITY) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "resulting quantity must not exceed " + MAX_QUANTITY);
            }
            item.increaseQuantity(quantity);
        }
        writeEvent(cartId, new CartItemAdded(productId, quantity, item.getQuantity(), item.getUnitPrice()));
        return items.findByCartId(cartId);
    }

    /** Removes the whole line (A-7); 404 if the product is not in the cart (A-5). */
    @Transactional
    public void removeItem(String cartId, String productId) {
        CartItem item = items.findById(new CartItemId(cartId, productId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "product " + productId + " is not in cart " + cartId));
        items.delete(item);
        writeEvent(cartId, new CartItemRemoved(productId, item.getQuantity()));
    }

    private void writeEvent(String cartId, Record payload) {
        try {
            String json = objectMapper.writeValueAsString(payload);
            outbox.save(new OutboxEvent(payload.getClass().getSimpleName(), cartId, json));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialize event " + payload, e);
        }
    }
}
