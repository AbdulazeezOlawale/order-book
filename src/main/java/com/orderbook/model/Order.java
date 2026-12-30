package com.orderbook.model;

import java.math.BigDecimal;
import java.util.UUID;

public record Order(
        String orderId,
        String userId,
        OrderSide side,
        BigDecimal price,
        int quantity) {

    public Order {
        if (orderId == null || orderId.isBlank()) {
            throw new IllegalArgumentException("Order ID is required");
        }

        if (userId == null || userId.isBlank()) {
            throw new IllegalArgumentException("User ID is required");
        }

        if (side == null) {
            throw new IllegalArgumentException("Order side is required");
        }

        if (price == null || price.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Price must be greater than zero");
        }

        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantity must be greater than zero");
        }
    }

    public static Order create(
            String userId,
            OrderSide side,
            BigDecimal price,
            int quantity) {
        return new Order(
                UUID.randomUUID().toString(),
                userId,
                side,
                price,
                quantity);
    }

    public Order withQuantity(int newQuantity) {
        return new Order(
                orderId,
                userId,
                side,
                price,
                newQuantity);
    }
}