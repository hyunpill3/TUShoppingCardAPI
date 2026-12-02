package com.example.shoppingcart.repository;

import com.example.shoppingcart.entity.Cart;
import com.example.shoppingcart.entity.CartItem;
import jakarta.persistence.PersistenceException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
class CartPersistenceTest {

    @Autowired
    private TestEntityManager em;

    @Autowired
    private CartRepository cartRepository;

    @Autowired
    private CartItemRepository cartItemRepository;

    @Test
    void persistsCartWithItemsAndPrices() {
        Cart cart = new Cart("cart-1");
        cart.addItem("sku-1", 2, new BigDecimal("19.99"));
        cartRepository.saveAndFlush(cart);
        em.clear();

        Cart loaded = cartRepository.findById("cart-1").orElseThrow();
        assertThat(loaded.getVersion()).isZero();
        assertThat(loaded.getItems()).hasSize(1);
        CartItem item = loaded.getItems().get(0);
        assertThat(item.getId()).isNotNull();
        assertThat(item.getQuantity()).isEqualTo(2);
        assertThat(item.getUnitPrice()).isEqualByComparingTo("19.99");
        assertThat(item.getLineTotal()).isEqualByComparingTo("39.98");
    }

    @Test
    void addingSameProductIncreasesQuantityKeepsPriceAndBumpsVersion() {
        Cart cart = new Cart("cart-1");
        cart.addItem("sku-1", 2, new BigDecimal("19.99"));
        cartRepository.saveAndFlush(cart);

        cart.addItem("sku-1", 3, new BigDecimal("5.00"));
        em.flush();
        em.clear();

        Cart loaded = cartRepository.findById("cart-1").orElseThrow();
        assertThat(loaded.getVersion()).isEqualTo(1L);
        assertThat(loaded.getItems()).hasSize(1);
        assertThat(loaded.getItems().get(0).getQuantity()).isEqualTo(5);
        assertThat(loaded.getItems().get(0).getUnitPrice()).isEqualByComparingTo("19.99");
    }

    @Test
    void removingItemDeletesRowAndBumpsVersion() {
        Cart cart = new Cart("cart-1");
        cart.addItem("sku-1", 2, new BigDecimal("19.99"));
        cart.addItem("sku-2", 1, new BigDecimal("1.50"));
        cartRepository.saveAndFlush(cart);

        assertThat(cart.removeItem("sku-1")).isPresent();
        assertThat(cart.removeItem("missing")).isEmpty();
        em.flush();
        em.clear();

        assertThat(cartItemRepository.findByCart_IdAndProductId("cart-1", "sku-1")).isEmpty();
        assertThat(cartItemRepository.findByCart_IdOrderByCreatedAtAsc("cart-1"))
                .extracting(CartItem::getProductId)
                .containsExactly("sku-2");
        assertThat(cartRepository.findById("cart-1").orElseThrow().getVersion()).isEqualTo(1L);
    }

    @Test
    void databaseRejectsDuplicateProductInSameCart() {
        cartRepository.saveAndFlush(new Cart("cart-1"));
        String insert = "INSERT INTO cart_item (id, cart_id, product_id, quantity, unit_price, created_at) "
                + "VALUES (RANDOM_UUID(), 'cart-1', 'sku-1', 1, 1.00, CURRENT_TIMESTAMP)";

        em.getEntityManager().createNativeQuery(insert).executeUpdate();

        assertThatThrownBy(() -> em.getEntityManager().createNativeQuery(insert).executeUpdate())
                .isInstanceOf(PersistenceException.class)
                .hasStackTraceContaining("UK_CART_ITEM_CART_PRODUCT");
    }
}
