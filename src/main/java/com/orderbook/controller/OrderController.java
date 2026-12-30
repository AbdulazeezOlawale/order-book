package com.orderbook.controller;

import com.orderbook.model.Order;
import com.orderbook.service.OrderBookService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderBookService orderBookService;

    public OrderController(OrderBookService orderBookService) {
        this.orderBookService = orderBookService;
    }

    // Create order
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Order createOrder(
            @Valid @RequestBody CreateOrderRequest request) {
        return orderBookService.createOrder(
                request.userId(),
                request.side(),
                request.price(),
                request.quantity());
    }

    // Get all orders
    @GetMapping
    public List<Order> getAllOrders() {
        return orderBookService.getAllOrders();
    }

    // Get order by ID
    @GetMapping("/{id}")
    public Order getOrder(@PathVariable String id) {
        return orderBookService.getOrder(id);
    }

    // Update quantity
    @PatchMapping("/{id}/quantity")
    public Order updateQuantity(
            @PathVariable String id,
            @Valid @RequestBody UpdateQuantityRequest request) {
        return orderBookService.updateQuantity(
                id,
                request.quantity());
    }

    // Cancel order
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancelOrder(@PathVariable String id) {
        orderBookService.cancelOrder(id);
    }

    // Count orders
    @GetMapping("/count")
    public int getOrderCount() {
        return orderBookService.getOrderCount();
    }
}