package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.Book;
import com.example.librarymanagementsystem.model.InventoryMovement;
import com.example.librarymanagementsystem.repository.BookRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class InventoryAdjustmentConcurrencyIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:18-alpine")
                    .withDatabaseName("inventory_concurrency")
                    .withUsername("library_test")
                    .withPassword("library_test_password");

    @DynamicPropertySource
    static void configurePostgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.liquibase.enabled", () -> true);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("library.security.admin.username", () -> "inventory-test-admin");
        registry.add("library.security.admin.password", () -> "inventory-test-password");
        registry.add("library.notifications.enabled", () -> false);
    }

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private InventoryService inventoryService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void concurrentPositiveAdjustmentsBothApplyWithoutLostUpdates() throws Exception {
        Book book = createBook("Concurrent positive inventory adjustment", 2);
        Long bookId = book.getId();

        long successfulAdjustments = runTwoConcurrently(() ->
                inventoryService.adjustStock(bookId, 3, InventoryMovement.Reason.PURCHASE,
                        "integration-admin", "concurrent-positive"));

        Book reloaded = bookRepository.findById(bookId).orElseThrow();
        assertThat(successfulAdjustments).isEqualTo(2);
        assertThat(reloaded.getTotalCopies()).isEqualTo(8);
        assertThat(reloaded.getAvailableCopies()).isEqualTo(8);
        assertThat(movementCount(bookId)).isEqualTo(2);
        assertThat(movementDeltaTotal(bookId)).isEqualTo(6);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM inventory_movements "
                        + "WHERE book_id = ? AND total_after - total_before <> quantity_delta",
                Integer.class, bookId)).isZero();
    }

    @Test
    void concurrentStockRemovalsCannotDriveInventoryBelowZero() throws Exception {
        Book book = createBook("Concurrent negative inventory adjustment", 5);
        Long bookId = book.getId();

        long successfulAdjustments = runTwoConcurrently(() ->
                inventoryService.adjustStock(bookId, -4, InventoryMovement.Reason.LOST,
                        "integration-admin", "concurrent-negative"));

        Book reloaded = bookRepository.findById(bookId).orElseThrow();
        assertThat(successfulAdjustments).isEqualTo(1);
        assertThat(reloaded.getTotalCopies()).isEqualTo(1);
        assertThat(reloaded.getAvailableCopies()).isEqualTo(1);
        assertThat(movementCount(bookId)).isEqualTo(1);
        assertThat(movementDeltaTotal(bookId)).isEqualTo(-4);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM books WHERE id = ? "
                        + "AND total_copies >= 0 AND available_copies >= 0 "
                        + "AND available_copies <= total_copies",
                Integer.class, bookId)).isEqualTo(1);
    }

    private Book createBook(String title, int copies) {
        Book book = new Book();
        book.setTitle(title);
        book.setAuthor("Inventory Concurrency Integration");
        book.setIsbn(UUID.randomUUID().toString().replace("-", "").substring(0, 13));
        book.setCategory("Concurrency");
        book.setTotalCopies(copies);
        book.setAvailableCopies(copies);
        return bookRepository.saveAndFlush(book);
    }

    private int movementCount(Long bookId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM inventory_movements WHERE book_id = ?",
                Integer.class, bookId);
    }

    private int movementDeltaTotal(Long bookId) {
        return jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(quantity_delta), 0) FROM inventory_movements WHERE book_id = ?",
                Integer.class, bookId);
    }

    private long runTwoConcurrently(Runnable operation) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Callable<Boolean> task = () -> {
            ready.countDown();
            if (!start.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Concurrent test start barrier timed out.");
            }
            try {
                operation.run();
                return true;
            } catch (IllegalArgumentException expectedInventoryConflict) {
                return false;
            }
        };
        try {
            Future<Boolean> first = executor.submit(task);
            Future<Boolean> second = executor.submit(task);
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            return (first.get(30, TimeUnit.SECONDS) ? 1 : 0)
                    + (second.get(30, TimeUnit.SECONDS) ? 1 : 0);
        } finally {
            executor.shutdownNow();
        }
    }
}
