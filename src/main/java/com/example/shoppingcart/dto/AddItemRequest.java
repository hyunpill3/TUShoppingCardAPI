package com.example.shoppingcart.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;

/** Validation limits from SPEC.md D-4. */
public record AddItemRequest(
        @NotNull @Pattern(regexp = AddItemRequest.ID_PATTERN) String productId,
        @NotNull @Min(1) @Max(1000) Integer quantity,
        @NotNull @DecimalMin("0.00") @Digits(integer = 17, fraction = 2) BigDecimal unitPrice) {

    public static final String ID_PATTERN = "[A-Za-z0-9_-]{1,64}";
}
