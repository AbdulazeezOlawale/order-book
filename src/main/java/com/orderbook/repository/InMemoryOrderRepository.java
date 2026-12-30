package com.orderbook.repository;

import com.orderbook.model.Order;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Repository
public class InMemoryOrderRepository {

    private final ConcurrentHashMap<String, Order> orders = new ConcurrentHashMap<>();

    // Add a new order
    public boolean save(Order order) {
        return orders.putIfAbsent(order.orderId(), order) == null;
    }

    // Retrieve an order
    public Optional<Order> findById(String orderId) {
        return Optional.ofNullable(orders.get(orderId));
    }

    // Retrieve all orders
    public List<Order> findAll() {
        return List.copyOf(orders.values());
    }

    // Remove an order
    public boolean deleteById(String orderId) {
        return orders.remove(orderId) != null;
    }

    // Update order quantity
    public Optional<Order> updateQuantity(
            String orderId,
            int newQuantity) {
        return Optional.ofNullable(
                orders.computeIfPresent(
                        orderId,
                        (id, existingOrder) -> existingOrder.withQuantity(newQuantity)));
    }

    // Count orders
    public int count() {
        return orders.size();
    }
}