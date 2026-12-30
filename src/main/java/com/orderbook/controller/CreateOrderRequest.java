package com.orderbook.controller;

import com.orderbook.model.OrderSide;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record CreateOrderRequest(

        @NotBlank String userId,

        @NotNull OrderSide side,

        @NotNull @DecimalMin(value = "0.0", inclusive = false) BigDecimal price,

        @Min(1) int quantity

) {
}