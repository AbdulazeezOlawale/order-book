package com.orderbook;

import com.orderbook.model.Order;
import com.orderbook.model.OrderSide;
import com.orderbook.repository.InMemoryOrderRepository;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

class OrderBookConcurrencyTest {

    @Test
    void shouldHandleConcurrentOrderCreation() throws Exception {

        InMemoryOrderRepository repository = new InMemoryOrderRepository();

        int numberOfOrders = 1000;
        int numberOfThreads = 20;

        ThreadPoolExecutor executor = new ThreadPoolExecutor(
                numberOfThreads,
                numberOfThreads,
                0L,
                TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(numberOfOrders));

        CountDownLatch ready = new CountDownLatch(numberOfThreads);

        CountDownLatch start = new CountDownLatch(1);

        CountDownLatch done = new CountDownLatch(numberOfOrders);

        try (executor) {

            for (int i = 0; i < numberOfOrders; i++) {

                final int orderNumber = i;

                executor.submit(() -> {

                    ready.countDown();

                    try {
                        start.await();

                        Order order = new Order(
                                "ORD-" + orderNumber,
                                "USER-" + orderNumber,
                                OrderSide.BUY,
                                new BigDecimal("90000000"),
                                10);

                        boolean saved = repository.save(order);

                        assertTrue(saved);

                    } catch (InterruptedException exception) {

                        Thread.currentThread().interrupt();
                        throw new RuntimeException(exception);

                    } finally {
                        done.countDown();
                    }
                });
            }

            assertTrue(
                    ready.await(10, TimeUnit.SECONDS),
                    "Workers did not become ready");

            start.countDown();

            assertTrue(
                    done.await(30, TimeUnit.SECONDS),
                    "Order creation timed out");

            assertEquals(numberOfOrders, repository.count());

            assertEquals(numberOfOrders, repository.findAll().size());

        } finally {

            start.countDown();
        }
    }
}
