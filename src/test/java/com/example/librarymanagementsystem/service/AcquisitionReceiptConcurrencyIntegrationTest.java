package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.*;
import com.example.librarymanagementsystem.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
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
class AcquisitionReceiptConcurrencyIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:18-alpine")
                    .withDatabaseName("acquisition_receipt_concurrency")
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
        registry.add("library.security.admin.username", () -> "acquisition-test-admin");
        registry.add("library.security.admin.password", () -> "acquisition-test-password");
        registry.add("library.notifications.enabled", () -> false);
    }

    @Autowired private AcquisitionService acquisitionService;
    @Autowired private AcquisitionSupplierRepository supplierRepository;
    @Autowired private AcquisitionFundRepository fundRepository;
    @Autowired private AcquisitionOrderRepository orderRepository;
    @Autowired private BookRepository bookRepository;
    @Autowired private InventoryMovementRepository movementRepository;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    void simultaneousReceiptsCannotExceedOutstandingOrderLineQuantity() throws Exception {
        AcquisitionSupplier supplier = new AcquisitionSupplier();
        supplier.setName("Concurrency supplier " + UUID.randomUUID());
        supplier = supplierRepository.saveAndFlush(supplier);

        AcquisitionFund fund = new AcquisitionFund();
        fund.setCode("F" + UUID.randomUUID().toString().replace("-", "").substring(0, 10));
        fund.setName("Concurrency test fund");
        fund.setAllocatedAmount(new BigDecimal("1000.00"));
        fund.setCommittedAmount(new BigDecimal("15.00"));
        fund.setSpentAmount(BigDecimal.ZERO);
        fund = fundRepository.saveAndFlush(fund);

        Book book = new Book();
        book.setTitle("Concurrent purchase receipt");
        book.setAuthor("Acquisition Concurrency Integration");
        book.setIsbn(UUID.randomUUID().toString().replace("-", "").substring(0, 13));
        book.setCategory("Concurrency");
        book.setTotalCopies(2);
        book.setAvailableCopies(2);
        book = bookRepository.saveAndFlush(book);

        AcquisitionOrder order = new AcquisitionOrder();
        order.setOrderNumber("PO-" + UUID.randomUUID());
        order.setSupplier(supplier);
        order.setFund(fund);
        order.setCreatedBy("integration-test");
        order.setStatus(AcquisitionOrder.Status.APPROVED);

        AcquisitionOrderLine line = new AcquisitionOrderLine();
        line.setOrder(order);
        line.setBook(book);
        line.setOrderedQuantity(3);
        line.setReceivedQuantity(0);
        line.setUnitCost(new BigDecimal("5.00"));
        order.getLines().add(line);
        order = orderRepository.saveAndFlush(order);

        Long orderId = order.getId();
        Long lineId = line.getId();
        Long bookId = book.getId();
        Long fundId = fund.getId();

        long successfulReceipts = runTwoConcurrently(
                () -> acquisitionService.receiveLine(orderId, lineId, 2, "integration-test"));

        AcquisitionOrder persistedOrder = orderRepository.findById(orderId).orElseThrow();
        AcquisitionOrderLine persistedLine = persistedOrder.getLines().get(0);
        AcquisitionFund persistedFund = fundRepository.findById(fundId).orElseThrow();
        Book persistedBook = bookRepository.findById(bookId).orElseThrow();

        assertThat(successfulReceipts).isEqualTo(1);
        assertThat(persistedLine.getReceivedQuantity()).isEqualTo(2);
        assertThat(persistedOrder.getStatus()).isEqualTo(AcquisitionOrder.Status.PARTIALLY_RECEIVED);
        assertThat(persistedFund.getCommittedAmount()).isEqualByComparingTo("5.00");
        assertThat(persistedFund.getSpentAmount()).isEqualByComparingTo("10.00");
        assertThat(persistedBook.getTotalCopies()).isEqualTo(4);
        assertThat(persistedBook.getAvailableCopies()).isEqualTo(4);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM inventory_movements WHERE book_id = ? AND reason = 'PURCHASE'",
                Integer.class, bookId)).isEqualTo(1);
        assertThat(movementRepository.findByBookIdOrderByOccurredAtDescIdDesc(
                bookId, org.springframework.data.domain.PageRequest.of(0, 10)).getTotalElements()).isEqualTo(1);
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
            } catch (IllegalArgumentException expectedOutstandingQuantityRejection) {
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
