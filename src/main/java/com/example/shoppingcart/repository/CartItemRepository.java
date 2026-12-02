package com.example.shoppingcart.repository;

import com.example.shoppingcart.entity.CartItem;
import org.springframework.data.repository.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Read-only access to cart items. Deliberately has no save/delete methods:
 * items are created, changed and removed only through the {@code Cart} aggregate.
 */
public interface CartItemRepository extends Repository<CartItem, UUID> {

    List<CartItem> findByCart_IdOrderByCreatedAtAsc(String cartId);

    Optional<CartItem> findByCart_IdAndProductId(String cartId, String productId);
}
