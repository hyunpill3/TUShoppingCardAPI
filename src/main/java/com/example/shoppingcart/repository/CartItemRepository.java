package com.example.shoppingcart.repository;

import com.example.shoppingcart.entity.CartItem;
import com.example.shoppingcart.entity.CartItemId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface CartItemRepository extends JpaRepository<CartItem, CartItemId> {

    @Query("select i from CartItem i where i.id.cartId = :cartId order by i.createdAt")
    List<CartItem> findByCartId(String cartId);
}
