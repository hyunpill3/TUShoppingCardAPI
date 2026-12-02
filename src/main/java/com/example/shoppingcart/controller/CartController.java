package com.example.shoppingcart.controller;

import com.example.shoppingcart.dto.AddItemRequest;
import com.example.shoppingcart.dto.CartResponse;
import com.example.shoppingcart.service.ShoppingCartService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import static com.example.shoppingcart.dto.AddItemRequest.ID_PATTERN;

@RestController
@RequestMapping("/carts/{cartId}/items")
public class CartController {

    private final ShoppingCartService service;

    public CartController(ShoppingCartService service) {
        this.service = service;
    }

    @GetMapping
    public CartResponse list(@PathVariable @Pattern(regexp = ID_PATTERN) String cartId) {
        return CartResponse.from(cartId, service.listItems(cartId));
    }

    @PostMapping
    public CartResponse add(@PathVariable @Pattern(regexp = ID_PATTERN) String cartId,
                            @Valid @RequestBody AddItemRequest request) {
        return CartResponse.from(cartId,
                service.addItem(cartId, request.productId(), request.quantity(), request.unitPrice()));
    }

    @DeleteMapping("/{productId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable @Pattern(regexp = ID_PATTERN) String cartId,
                       @PathVariable @Pattern(regexp = ID_PATTERN) String productId) {
        service.removeItem(cartId, productId);
    }

    /** Concurrent change of the same cart line (D-5). The client may retry. */
    @ExceptionHandler({ObjectOptimisticLockingFailureException.class, DataIntegrityViolationException.class})
    public ProblemDetail conflict() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "The cart was modified concurrently; please retry.");
    }
}
