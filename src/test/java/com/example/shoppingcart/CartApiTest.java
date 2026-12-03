package com.example.shoppingcart;

import com.example.shoppingcart.outbox.OutboxEvent;
import com.example.shoppingcart.outbox.OutboxEventRepository;
import com.example.shoppingcart.outbox.OutboxPublisher;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class CartApiTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private OutboxEventRepository outbox;

    @Autowired
    private OutboxPublisher publisher;

    @Test
    void addListRemoveViaHttp() throws Exception {
        String cartId = newCartId();

        addItem(cartId, "sku-1", 2, "19.99");
        mvc.perform(get("/carts/{cartId}/items", cartId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].productId").value("sku-1"))
                .andExpect(jsonPath("$.items[0].quantity").value(2))
                .andExpect(jsonPath("$.total").value(39.98));

        mvc.perform(delete("/carts/{cartId}/items/{productId}", cartId, "sku-1"))
                .andExpect(status().isNoContent());
        mvc.perform(get("/carts/{cartId}/items", cartId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    void addingAnItemWritesOneOutboxRow() throws Exception {
        String cartId = newCartId();

        addItem(cartId, "sku-1", 2, "19.99");

        List<OutboxEvent> events = eventsFor(cartId);
        assertThat(events).hasSize(1);
        assertThat(events.get(0).getEventType()).isEqualTo("CartItemAdded");
        assertThat(events.get(0).getPayload()).contains("\"productId\":\"sku-1\"", "\"resultingQuantity\":2");
    }

    @Test
    void publisherMarksEventsAsPublished() throws Exception {
        String cartId = newCartId();
        addItem(cartId, "sku-1", 1, "5.00");
        mvc.perform(delete("/carts/{cartId}/items/{productId}", cartId, "sku-1"))
                .andExpect(status().isNoContent());

        publisher.publishPending();

        assertThat(eventsFor(cartId))
                .extracting(OutboxEvent::getEventType)
                .containsExactly("CartItemAdded", "CartItemRemoved");
        assertThat(eventsFor(cartId))
                .allSatisfy(event -> assertThat(event.getPublishedAt()).isNotNull());
    }

    @Test
    void reAddingAProductIncreasesQuantityAndKeepsOriginalPrice() throws Exception {
        String cartId = newCartId();
        addItem(cartId, "sku-1", 2, "19.99");

        postItem(cartId, "sku-1", 1, "5.00")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].quantity").value(3))
                .andExpect(jsonPath("$.items[0].unitPrice").value(19.99))
                .andExpect(jsonPath("$.total").value(59.97));
    }

    @Test
    void invalidQuantityReturns400AndChangesNothing() throws Exception {
        String cartId = newCartId();

        postItem(cartId, "sku-1", 0, "1.00").andExpect(status().isBadRequest());
        postItem(cartId, "sku-1", -1, "1.00").andExpect(status().isBadRequest());

        addItem(cartId, "sku-1", 1000, "1.00");
        postItem(cartId, "sku-1", 1, "1.00").andExpect(status().isBadRequest());

        mvc.perform(get("/carts/{cartId}/items", cartId))
                .andExpect(jsonPath("$.items[0].quantity").value(1000));
        assertThat(eventsFor(cartId)).hasSize(1);
    }

    @Test
    void removingAMissingProductReturns404() throws Exception {
        String cartId = newCartId();
        addItem(cartId, "sku-1", 1, "1.00");

        mvc.perform(delete("/carts/{cartId}/items/{productId}", cartId, "sku-2"))
                .andExpect(status().isNotFound());
        assertThat(eventsFor(cartId)).hasSize(1);
    }

    private void addItem(String cartId, String productId, int quantity, String unitPrice) throws Exception {
        postItem(cartId, productId, quantity, unitPrice).andExpect(status().isOk());
    }

    private ResultActions postItem(String cartId, String productId, int quantity, String unitPrice) throws Exception {
        return mvc.perform(post("/carts/{cartId}/items", cartId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"productId":"%s","quantity":%d,"unitPrice":%s}
                        """.formatted(productId, quantity, unitPrice)));
    }

    /** Outbox rows for one cart, in publish (id) order. */
    private List<OutboxEvent> eventsFor(String cartId) {
        return outbox.findAll(Sort.by("id")).stream()
                .filter(event -> event.getCartId().equals(cartId))
                .toList();
    }

    /** Tests share one in-memory database, so each uses its own cart. */
    private static String newCartId() {
        return "cart-" + UUID.randomUUID();
    }
}
