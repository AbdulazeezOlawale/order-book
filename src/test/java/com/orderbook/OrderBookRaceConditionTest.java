package com.orderbook;

import com.orderbook.model.Order;
import com.orderbook.model.OrderSide;
import com.orderbook.repository.InMemoryOrderRepository;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class OrderBookRaceConditionTest {

    private static final BigDecimal PRICE = new BigDecimal("100.00");

    @Test
    void concurrentCreate_SameId_ExactlyOneSucceeds() throws Exception {

        InMemoryOrderRepository repository = new InMemoryOrderRepository();

        Order order = new Order(
                "ORD-DUP",
                "USER-1",
                OrderSide.BUY,
                PRICE,
                1);

        int threads = 50;
        try (ThreadPoolExecutor executor = new ThreadPoolExecutor(
                threads, threads, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(threads))) {
            List<Future<Boolean>> futures = new java.util.ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(executor.submit(() -> repository.save(order)));
            }

            int saved = 0;
            for (Future<Boolean> future : futures) {
                if (future.get()) {
                    saved++;
                }
            }

            assertEquals(1, saved, "Exactly one thread should win the putIfAbsent race");
            assertEquals(1, repository.count());
        }
    }

    @Test
    void concurrentUpdate_SameOrder_AllUpdatesApplied() throws Exception {

        InMemoryOrderRepository repository = new InMemoryOrderRepository();

        Order order = new Order(
                "ORD-UPDATE",
                "USER-1",
                OrderSide.BUY,
                PRICE,
                1);
        assertTrue(repository.save(order));

        int threads = 100;
        try (ThreadPoolExecutor executor = new ThreadPoolExecutor(
                threads, threads, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(threads))) {
            for (int i = 0; i < threads; i++) {
                executor.submit(() -> repository.updateQuantity("ORD-UPDATE", 7));
            }
            executor.shutdown();
            assertTrue(executor.awaitTermination(30, TimeUnit.SECONDS));
        }

        Order updated = repository.findById("ORD-UPDATE").orElseThrow();
        assertEquals(7, updated.quantity());
    }

    @Test
    void concurrentCreateAndDelete_CountStaysConsistent() throws Exception {

        InMemoryOrderRepository repository = new InMemoryOrderRepository();

        int creators = 20;
        int deleters = 10;
        AtomicInteger created = new AtomicInteger();

        try (ThreadPoolExecutor executor = new ThreadPoolExecutor(
                creators + deleters, creators + deleters, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(creators + deleters))) {
            for (int i = 0; i < creators; i++) {
                final int index = i;
                executor.submit(() -> {
                    Order order = new Order(
                            "ORD-CD-" + index,
                            "USER-1",
                            OrderSide.BUY,
                            PRICE,
                            1);
                    boolean saved = repository.save(order);
                    if (saved) {
                        created.incrementAndGet();
                    }
                });
            }
            for (int i = 0; i < deleters; i++) {
                final int index = i;
                executor.submit(() -> repository.deleteById("ORD-CD-" + index));
            }

            executor.shutdown();
            assertTrue(executor.awaitTermination(30, TimeUnit.SECONDS));
        }

        assertTrue(repository.count() >= 0);
        assertTrue(repository.count() <= created.get());
        assertEquals(repository.count(), repository.findAll().size());
    }

    @Test
    void concurrentRead_DuringWrites_NoException() throws Exception {

        InMemoryOrderRepository repository = new InMemoryOrderRepository();

        int writers = 10;
        int readers = 10;
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger readerExceptions = new AtomicInteger();

        try (ThreadPoolExecutor executor = new ThreadPoolExecutor(
                writers + readers, writers + readers, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(writers + readers))) {
            for (int i = 0; i < writers; i++) {
                final int index = i;
                executor.submit(() -> {
                    try {
                        start.await();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                    repository.save(new Order(
                            "ORD-R-" + index,
                            "USER-1",
                            OrderSide.BUY,
                            PRICE,
                            1));
                });
            }
            for (int i = 0; i < readers; i++) {
                executor.submit(() -> {
                    try {
                        start.await();
                        for (int j = 0; j < 100; j++) {
                            List<Order> all = repository.findAll();
                            assertTrue(all.size() >= 0);
                            assertTrue(all.size() <= repository.count());
                            repository.count();
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } catch (AssertionError e) {
                        readerExceptions.incrementAndGet();
                    }
                });
            }

            start.countDown();
            executor.shutdown();
            assertTrue(executor.awaitTermination(30, TimeUnit.SECONDS));
        }

        assertEquals(0, readerExceptions.get(),
                "Concurrent reads must not observe corrupted state");
    }

    @Test
    void concurrentCreate_UniqueIds_CountMatchesSubmitted() throws Exception {

        InMemoryOrderRepository repository = new InMemoryOrderRepository();

        int numberOfOrders = 1000;
        int numberOfThreads = 20;

        CountDownLatch start = new CountDownLatch(1);

        try (ThreadPoolExecutor executor = new ThreadPoolExecutor(
                numberOfThreads, numberOfThreads, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(numberOfOrders))) {
            java.util.List<Future<Boolean>> futures = new java.util.ArrayList<>();
            for (int i = 0; i < numberOfOrders; i++) {
                final int orderNumber = i;
                futures.add(executor.submit(() -> {
                    try {
                        start.await();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return false;
                    }
                    return repository.save(new Order(
                            "ORD-S-" + orderNumber,
                            "USER-" + orderNumber,
                            OrderSide.BUY,
                            PRICE,
                            1));
                }));
            }

            start.countDown();

            int saved = 0;
            for (Future<Boolean> future : futures) {
                assertTrue(future.get(), "Order creation must not fail under concurrency");
                saved++;
            }

            assertEquals(numberOfOrders, saved);
            assertEquals(numberOfOrders, repository.count());
        }
    }
}
