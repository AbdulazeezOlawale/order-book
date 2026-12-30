package com.orderbook.service;

import com.orderbook.model.Order;
import com.orderbook.model.OrderSide;
import com.orderbook.repository.InMemoryOrderRepository;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

@Service
public class OrderBookService {

    private final InMemoryOrderRepository repository;

    public OrderBookService(InMemoryOrderRepository repository) {
        this.repository = repository;
    }

    // Create order
    public Order createOrder(
            String userId,
            OrderSide side,
            BigDecimal price,
            int quantity) {
        Order order = Order.create(userId, side, price, quantity);

        boolean saved = repository.save(order);

        if (!saved) {
            throw new IllegalStateException("Order ID already exists");
        }

        return order;
    }

    // Get order
    public Order getOrder(String orderId) {
        return repository.findById(orderId)
                .orElseThrow(() -> new OrderNotFoundException(orderId));
    }

    // Get all orders
    public List<Order> getAllOrders() {
        return repository.findAll();
    }

    // Update quantity
    public Order updateQuantity(String orderId, int quantity) {

        if (quantity <= 0) {
            throw new IllegalArgumentException(
                    "Quantity must be greater than zero");
        }

        return repository.updateQuantity(orderId, quantity)
                .orElseThrow(() -> new OrderNotFoundException(orderId));
    }

    // Cancel order
    public void cancelOrder(String orderId) {
        boolean deleted = repository.deleteById(orderId);

        if (!deleted) {
            throw new OrderNotFoundException(orderId);
        }
    }

    // Count orders
    public int getOrderCount() {
        return repository.count();
    }
}
