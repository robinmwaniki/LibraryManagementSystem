package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.Book;
import com.example.librarymanagementsystem.model.BookReservation;
import com.example.librarymanagementsystem.model.BorrowingRecord;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.repository.BookRepository;
import com.example.librarymanagementsystem.repository.BookReservationRepository;
import com.example.librarymanagementsystem.repository.BorrowingRepository;
import com.example.librarymanagementsystem.repository.MemberRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDateTime;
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
class ReservationCollectionConcurrencyIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:18-alpine")
                    .withDatabaseName("reservation_collection_concurrency")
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
        registry.add("library.security.admin.username", () -> "reservation-test-admin");
        registry.add("library.security.admin.password", () -> "reservation-test-password");
        registry.add("library.notifications.enabled", () -> false);
    }

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private BookReservationRepository reservationRepository;

    @Autowired
    private BorrowingRepository borrowingRepository;

    @Autowired
    private ReservationService reservationService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void simultaneousCollectionRequestsCreateExactlyOneBorrowingRecord() throws Exception {
        Book book = new Book();
        book.setTitle("Concurrent reservation collection");
        book.setAuthor("Reservation Concurrency Integration");
        book.setIsbn(UUID.randomUUID().toString().replace("-", "").substring(0, 13));
        book.setCategory("Concurrency");
        book.setTotalCopies(1);
        // A READY reservation already holds the only copy.
        book.setAvailableCopies(0);
        book = bookRepository.saveAndFlush(book);

        Member member = new Member();
        member.setFirstName("Concurrent");
        member.setLastName("Collector");
        member.setEmail("reservation.collector." + UUID.randomUUID() + "@example.test");
        member.setPhone("+254700000001");
        member = memberRepository.saveAndFlush(member);

        BookReservation reservation = new BookReservation();
        reservation.setBook(book);
        reservation.setMember(member);
        reservation.setStatus(BookReservation.ReservationStatus.READY);
        reservation.setReadyAt(LocalDateTime.now().minusMinutes(1));
        reservation.setExpiresAt(LocalDateTime.now().plusHours(2));
        reservation = reservationRepository.saveAndFlush(reservation);

        Long reservationId = reservation.getId();
        Long bookId = book.getId();
        Long memberId = member.getId();

        long successfulCollections = runTwoConcurrently(
                () -> reservationService.collectReservation(reservationId));

        BookReservation persistedReservation = reservationRepository.findById(reservationId).orElseThrow();
        assertThat(successfulCollections).isEqualTo(1);
        assertThat(persistedReservation.getStatus())
                .isEqualTo(BookReservation.ReservationStatus.COLLECTED);
        assertThat(borrowingRepository.findByBookId(bookId))
                .filteredOn(loan -> loan.getMember().getId().equals(memberId)
                        && loan.getStatus() == BorrowingRecord.BorrowStatus.BORROWED)
                .hasSize(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM borrowing_records WHERE book_id = ? AND member_id = ? AND status = 'BORROWED'",
                Integer.class, bookId, memberId)).isEqualTo(1);
        assertThat(bookRepository.findById(bookId).orElseThrow().getAvailableCopies()).isZero();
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
            } catch (IllegalStateException expectedAlreadyCollected) {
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
