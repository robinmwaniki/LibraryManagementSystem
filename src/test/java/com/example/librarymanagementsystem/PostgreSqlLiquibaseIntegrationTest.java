package com.example.librarymanagementsystem;

import org.junit.jupiter.api.Test;
import liquibase.Contexts;
import liquibase.LabelExpression;
import liquibase.Liquibase;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import com.example.librarymanagementsystem.model.Book;
import com.example.librarymanagementsystem.model.BookReservation;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.model.LibraryUser;
import com.example.librarymanagementsystem.model.DigitalTitle;
import com.example.librarymanagementsystem.repository.DigitalTitleRepository;
import com.example.librarymanagementsystem.repository.DigitalLoanRepository;
import com.example.librarymanagementsystem.repository.LibraryUserRepository;
import com.example.librarymanagementsystem.service.DigitalLoanService;
import com.example.librarymanagementsystem.model.BorrowingRecord;
import com.example.librarymanagementsystem.model.InventoryMovement;
import com.example.librarymanagementsystem.model.AuditLog;
import com.example.librarymanagementsystem.model.InventoryReconciliation;
import com.example.librarymanagementsystem.model.SerialSubscription;
import com.example.librarymanagementsystem.repository.AcquisitionFundRepository;
import com.example.librarymanagementsystem.service.AcquisitionService;
import com.example.librarymanagementsystem.service.ReservationService;
import com.example.librarymanagementsystem.repository.BookRepository;
import com.example.librarymanagementsystem.repository.BookReservationRepository;
import com.example.librarymanagementsystem.repository.MemberRepository;
import com.example.librarymanagementsystem.repository.BorrowingRepository;
import com.example.librarymanagementsystem.repository.InventoryMovementRepository;
import com.example.librarymanagementsystem.repository.AuditLogRepository;
import com.example.librarymanagementsystem.repository.InventoryReconciliationRepository;
import com.example.librarymanagementsystem.service.BorrowingService;
import com.example.librarymanagementsystem.service.InventoryService;
import com.example.librarymanagementsystem.service.InventoryReconciliationService;
import com.example.librarymanagementsystem.service.SerialsService;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.TimeoutException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies the real PostgreSQL 18 schema migration and Hibernate mapping.
 * The test is skipped automatically on machines without a Docker daemon.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class PostgreSqlLiquibaseIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:18-alpine")
                    .withDatabaseName("library_integration")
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
        registry.add("library.security.admin.username", () -> "integration-admin");
        registry.add("library.security.admin.password", () -> "integration-test-password");
        registry.add("library.notifications.enabled", () -> false);
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private DigitalTitleRepository digitalTitleRepository;

    @Autowired
    private DigitalLoanRepository digitalLoanRepository;

    @Autowired
    private LibraryUserRepository libraryUserRepository;

    @Autowired
    private com.example.librarymanagementsystem.service.LibraryUserService libraryUserService;

    @Autowired
    private DigitalLoanService digitalLoanService;

    @Autowired
    private com.example.librarymanagementsystem.service.DigitalContentService digitalContentService;

    @Autowired
    private com.example.librarymanagementsystem.service.DigitalRightsReviewService digitalRightsReviewService;

    @Autowired
    private com.example.librarymanagementsystem.service.DigitalBookmarkService digitalBookmarkService;

    @Autowired
    private com.example.librarymanagementsystem.service.DigitalReadingProgressService digitalReadingProgressService;

    @Autowired
    private BookReservationRepository reservationRepository;

    @Autowired
    private BorrowingRepository borrowingRepository;

    @Autowired
    private BorrowingService borrowingService;

    @Autowired
    private InventoryService inventoryService;

    @Autowired
    private InventoryMovementRepository inventoryMovementRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private InventoryReconciliationRepository inventoryReconciliationRepository;

    @Autowired
    private InventoryReconciliationService inventoryReconciliationService;

    @Autowired
    private ReservationService reservationService;

    @Autowired
    private AcquisitionService acquisitionService;

    @Autowired
    private AcquisitionFundRepository acquisitionFundRepository;

    @Autowired
    private SerialsService serialsService;
    @Autowired
    private com.example.librarymanagementsystem.service.FineLedgerService fineLedgerService;


    @Test
    void liquibaseUpgradesAnExistingPostgreSqlDatabaseWithoutLosingExistingSettings() throws Exception {
        String databaseName = "library_upgrade_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String adminUrl = POSTGRES.getJdbcUrl().replace(
                "/" + POSTGRES.getDatabaseName(), "/postgres");
        String upgradeUrl = POSTGRES.getJdbcUrl().replace(
                "/" + POSTGRES.getDatabaseName(), "/" + databaseName);

        try (Connection adminConnection = DriverManager.getConnection(
                adminUrl, POSTGRES.getUsername(), POSTGRES.getPassword());
                Statement statement = adminConnection.createStatement()) {
            statement.execute("CREATE DATABASE " + databaseName);
        }

        try {
            try (Connection connection = DriverManager.getConnection(
                    upgradeUrl, POSTGRES.getUsername(), POSTGRES.getPassword())) {
                Database database = DatabaseFactory.getInstance()
                        .findCorrectDatabaseImplementation(new JdbcConnection(connection));
                database.setDefaultSchemaName("public");
                Liquibase liquibase = new Liquibase(
                        "db/changelog/db.changelog-master.yaml",
                        new ClassLoaderResourceAccessor(
                                Thread.currentThread().getContextClassLoader()),
                        database);

                // Changesets 001-022 represent the previously released schema.
                liquibase.update(22, new Contexts(), new LabelExpression());

                int appliedBeforeUpgrade;
                int settingsBeforeUpgrade;
                try (Statement query = connection.createStatement()) {
                    try (ResultSet result = query.executeQuery(
                            "SELECT COUNT(*) FROM databasechangelog")) {
                        result.next();
                        appliedBeforeUpgrade = result.getInt(1);
                    }
                    try (ResultSet result = query.executeQuery(
                            "SELECT COUNT(*) FROM library_settings WHERE id = 1")) {
                        result.next();
                        settingsBeforeUpgrade = result.getInt(1);
                    }
                }

                assertThat(appliedBeforeUpgrade).isEqualTo(22);
                assertThat(settingsBeforeUpgrade).isEqualTo(1);
                assertThat(tableExists(connection, "digital_bookmarks")).isTrue();
                assertThat(columnExists(connection, "digital_titles", "storage_key")).isFalse();

                // Apply the pending changeset to the existing database.
                liquibase.update(new Contexts(), new LabelExpression());

                int appliedAfterUpgrade;
                int settingsAfterUpgrade;
                try (Statement query = connection.createStatement()) {
                    try (ResultSet result = query.executeQuery(
                            "SELECT COUNT(*) FROM databasechangelog")) {
                        result.next();
                        appliedAfterUpgrade = result.getInt(1);
                    }
                    try (ResultSet result = query.executeQuery(
                            "SELECT COUNT(*) FROM library_settings WHERE id = 1")) {
                        result.next();
                        settingsAfterUpgrade = result.getInt(1);
                    }
                }

                assertThat(appliedAfterUpgrade).isEqualTo(30);
                assertThat(settingsAfterUpgrade).isEqualTo(settingsBeforeUpgrade);
                assertThat(tableExists(connection, "digital_bookmarks")).isTrue();
                assertThat(tableExists(connection, "digital_reader_email_tokens")).isTrue();
                assertThat(columnExists(connection, "library_users", "email_verified")).isTrue();
                assertThat(columnExists(connection, "library_users", "google_subject")).isTrue();
                assertThat(columnExists(connection, "digital_loans", "library_user_id")).isTrue();
                assertThat(columnExists(connection, "digital_reading_progress", "library_user_id")).isTrue();
                assertThat(columnExists(connection, "digital_bookmarks", "library_user_id")).isTrue();
                assertThat(columnExists(connection, "digital_bookmarks", "page_number")).isTrue();
                assertThat(columnExists(connection, "digital_titles", "storage_key")).isTrue();
            }
        } finally {
            try (Connection adminConnection = DriverManager.getConnection(
                    adminUrl, POSTGRES.getUsername(), POSTGRES.getPassword());
                    Statement statement = adminConnection.createStatement()) {
                statement.execute("DROP DATABASE IF EXISTS " + databaseName + " WITH (FORCE)");
            }
        }
    }

    private boolean tableExists(Connection connection, String tableName) throws Exception {
        try (var statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM information_schema.tables "
                        + "WHERE table_schema = 'public' AND table_name = ?")) {
            statement.setString(1, tableName);
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getInt(1) == 1;
            }
        }
    }

    private boolean columnExists(Connection connection, String tableName, String columnName)
            throws Exception {
        try (var statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM information_schema.columns "
                        + "WHERE table_schema = 'public' AND table_name = ? AND column_name = ?")) {
            statement.setString(1, tableName);
            statement.setString(2, columnName);
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getInt(1) == 1;
            }
        }
    }

    @Test
    void liquibaseCreatesAllApplicationTablesAndHibernateValidatesMappings() {
        assertThat(tableExists("books")).isTrue();
        assertThat(tableExists("members")).isTrue();
        assertThat(tableExists("library_settings")).isTrue();
        assertThat(tableExists("borrowing_records")).isTrue();
        assertThat(tableExists("book_reservations")).isTrue();
        assertThat(tableExists("fine_payments")).isTrue();
        assertThat(tableExists("fine_adjustments")).isTrue();
        assertThat(tableExists("audit_logs")).isTrue();
        assertThat(tableExists("library_notifications")).isTrue();
        assertThat(tableExists("inventory_movements")).isTrue();
        assertThat(tableExists("library_users")).isTrue();
        assertThat(tableExists("inventory_reconciliations")).isTrue();
        assertThat(tableExists("serial_subscriptions")).isTrue();
        assertThat(tableExists("serial_issues")).isTrue();
        assertThat(tableExists("digital_titles")).isTrue();
        assertThat(columnExists("digital_titles", "loan_period_days")).isTrue();
        assertThat(columnExists("digital_titles", "max_concurrent_readers")).isTrue();
        assertThat(tableExists("digital_loans")).isTrue();
        assertThat(indexExists("idx_digital_loans_title_active")).isTrue();
        assertThat(indexExists("idx_digital_loans_member_active")).isTrue();
        assertThat(columnExists("digital_loans", "library_user_id")).isTrue();
        assertThat(indexExists("idx_digital_loans_library_user_active")).isTrue();
        Integer digitalLoanOwnerConstraint = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.table_constraints "
                        + "WHERE table_schema = current_schema() AND table_name = 'digital_loans' "
                        + "AND constraint_name = 'ck_digital_loan_owner' AND constraint_type = 'CHECK'",
                Integer.class);
        assertThat(digitalLoanOwnerConstraint).isEqualTo(1);
        assertThat(columnExists("digital_titles", "rights_review_status")).isTrue();
        assertThat(columnExists("digital_titles", "rights_reviewed_by")).isTrue();
        assertThat(columnExists("digital_titles", "rights_reviewed_at")).isTrue();
        assertThat(columnExists("digital_titles", "rights_review_notes")).isTrue();
        assertThat(indexExists("idx_digital_titles_rights_review")).isTrue();
        assertThat(tableExists("digital_reading_progress")).isTrue();
        assertThat(tableExists("digital_bookmarks")).isTrue();
        assertThat(columnExists("digital_reading_progress", "library_user_id")).isTrue();
        assertThat(columnExists("digital_bookmarks", "library_user_id")).isTrue();
        assertThat(indexExists("idx_digital_bookmarks_user_title")).isTrue();
        assertThat(checkConstraintExists("ck_digital_progress_owner")).isTrue();
        assertThat(checkConstraintExists("ck_digital_bookmark_owner")).isTrue();
        assertThat(columnExists("digital_bookmarks", "page_number")).isTrue();
        assertThat(indexExists("idx_digital_bookmarks_member_title")).isTrue();
        assertThat(columnExists("digital_reading_progress", "page_number")).isTrue();
        assertThat(columnExists("library_users", "member_id")).isTrue();
        assertThat(indexExists("idx_inventory_reconciliations_status_created")).isTrue();
        assertThat(indexExists("idx_borrowings_borrow_date")).isTrue();
        assertThat(indexExists("idx_borrowings_return_date")).isTrue();
        assertThat(indexExists("idx_books_category")).isTrue();
        assertThat(columnExists("members", "email_reminders_enabled")).isTrue();
        assertThat(columnExists("members", "in_app_notifications_enabled")).isTrue();
        assertThat(columnExists("members", "sms_reminders_enabled")).isTrue();
        assertThat(columnExists("library_settings", "sms_notifications_enabled")).isTrue();
        assertThat(columnExists("library_notifications", "sms_status")).isTrue();
        assertThat(indexExists("idx_library_notifications_sms_retry")).isTrue();
        assertThat(indexExists("idx_digital_titles_active_title")).isTrue();
        assertThat(checkConstraintExists("ck_books_copy_counts")).isTrue();
        assertThat(tableExists("databasechangelog")).isTrue();
        assertThat(tableExists("digital_reader_email_tokens")).isTrue();
        assertThat(columnExists("library_users", "email")).isTrue();
        assertThat(columnExists("library_users", "email_verified")).isTrue();
        assertThat(columnExists("library_users", "google_subject")).isTrue();
        Integer googleSubjectUniqueConstraint = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.table_constraints "
                        + "WHERE table_schema = current_schema() AND table_name = 'library_users' "
                        + "AND constraint_name = 'uk_library_users_google_subject' "
                        + "AND constraint_type = 'UNIQUE'", Integer.class);
        assertThat(googleSubjectUniqueConstraint).isEqualTo(1);

        Integer changesets = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM databasechangelog", Integer.class);
        assertThat(changesets).isEqualTo(30);

        Integer defaultCurrency = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM library_settings WHERE id = 1 AND currency_code = 'KES'",
                Integer.class);
        assertThat(defaultCurrency).isEqualTo(1);

        Integer defaultSettings = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM library_settings WHERE id = 1 AND loan_period_days = 14",
                Integer.class);
        assertThat(defaultSettings).isEqualTo(1);
    }

    @Test
    void bookAndMemberSearchQueriesApplyPaginationInsidePostgreSql() {
        List<Book> books = java.util.stream.IntStream.rangeClosed(1, 3).mapToObj(index -> {
            Book book = new Book();
            book.setTitle("Pagination Catalogue " + index);
            book.setAuthor("Pagination Author");
            book.setIsbn("97800000010" + index);
            book.setPublisher("Northwind Press");
            book.setCategory("Testing");
            book.setTotalCopies(2);
            book.setAvailableCopies(2);
            return book;
        }).toList();
        bookRepository.saveAll(books);

        List<Member> members = java.util.stream.IntStream.rangeClosed(1, 3).mapToObj(index -> {
            Member member = new Member();
            member.setFirstName("Pagination");
            member.setLastName("Member " + index);
            member.setEmail("pagination.member." + index + "@example.test");
            member.setPhone("+2547000000" + index);
            member.setStatus(Member.MembershipStatus.ACTIVE);
            return member;
        }).toList();
        memberRepository.saveAll(members);

        Page<Book> firstBookPage = bookRepository.searchBooks("Pagination", "Testing", false,
                PageRequest.of(0, 2, Sort.by("id")));
        Page<Book> secondBookPage = bookRepository.searchBooks("Pagination", "Testing", false,
                PageRequest.of(1, 2, Sort.by("id")));
        assertThat(firstBookPage.getContent()).hasSize(2);
        assertThat(firstBookPage.getTotalElements()).isEqualTo(3);
        assertThat(firstBookPage.getTotalPages()).isEqualTo(2);
        assertThat(secondBookPage.getContent()).hasSize(1);

        // Publisher is a searchable field even when the search term differs from title/author.
        Page<Book> publisherMatches = bookRepository.searchBooks("NORTHWIND", null, false,
                PageRequest.of(0, 10, Sort.by("title")));
        assertThat(publisherMatches.getContent()).hasSize(3);
        assertThat(publisherMatches.getContent()).allMatch(book -> "Northwind Press".equals(book.getPublisher()));

        Page<Member> firstMemberPage = memberRepository.searchMembers("Pagination",
                Member.MembershipStatus.ACTIVE, PageRequest.of(0, 2, Sort.by("id")));
        Page<Member> secondMemberPage = memberRepository.searchMembers("Pagination",
                Member.MembershipStatus.ACTIVE, PageRequest.of(1, 2, Sort.by("id")));
        assertThat(firstMemberPage.getContent()).hasSize(2);
        assertThat(firstMemberPage.getTotalElements()).isEqualTo(3);
        assertThat(firstMemberPage.getTotalPages()).isEqualTo(2);
        assertThat(secondMemberPage.getContent()).hasSize(1);
    }



    @Test
    void borrowingSearchHandlesOptionalFiltersInPostgreSqlWithoutUnboundNullParameters() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Book book = createBook("Borrowing filter " + suffix, 3, 3);
        Member member = createMember("borrowing-filter." + suffix);
        java.time.LocalDateTime now = java.time.LocalDateTime.now().withNano(0);

        BorrowingRecord overdue = analyticsLoan(
                book, member, now.minusDays(5), now.minusDays(1), null,
                BorrowingRecord.BorrowStatus.BORROWED, 0.0);
        BorrowingRecord current = analyticsLoan(
                book, member, now.minusDays(20), now.plusDays(5), null,
                BorrowingRecord.BorrowStatus.BORROWED, 0.0);
        BorrowingRecord returned = analyticsLoan(
                book, member, now.minusDays(2), now.minusDays(1), now.minusDays(1),
                BorrowingRecord.BorrowStatus.RETURNED, 0.0);
        borrowingRepository.saveAllAndFlush(List.of(overdue, current, returned));

        Page<BorrowingRecord> unfiltered = borrowingService.searchBorrowings(
                null, false, null, null, null, PageRequest.of(0, 10, Sort.by("id")));
        assertThat(unfiltered.getTotalElements()).isGreaterThanOrEqualTo(3);

        Page<BorrowingRecord> memberLoans = borrowingService.searchBorrowings(
                null, false, member.getId(), null, null, PageRequest.of(0, 10, Sort.by("id")));
        assertThat(memberLoans.getTotalElements()).isEqualTo(3);

        Page<BorrowingRecord> overdueLoans = borrowingService.searchBorrowings(
                null, true, member.getId(), null, null, PageRequest.of(0, 10, Sort.by("id")));
        assertThat(overdueLoans.getContent()).extracting(BorrowingRecord::getId)
                .containsExactly(overdue.getId());

        Page<BorrowingRecord> returnedInRange = borrowingService.searchBorrowings(
                BorrowingRecord.BorrowStatus.RETURNED, false, member.getId(),
                now.minusDays(3), now.minusDays(1), PageRequest.of(0, 10, Sort.by("id")));
        assertThat(returnedInRange.getContent()).extracting(BorrowingRecord::getId)
                .containsExactly(returned.getId());
    }

    @Test
    void reportAggregatesAndPaginationAreExecutedByPostgreSql() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String category = "Analytics-" + suffix;
        Book firstBook = createBook("Analytics Popular " + suffix, 3, 3);
        firstBook.setCategory(category);
        firstBook = bookRepository.saveAndFlush(firstBook);
        String firstBookTitle = firstBook.getTitle();
        Book secondBook = createBook("Analytics Other " + suffix, 2, 2);
        secondBook.setCategory(category);
        secondBook = bookRepository.saveAndFlush(secondBook);
        Member member = createMember("analytics." + suffix);

        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        BorrowingRecord first = analyticsLoan(firstBook, member, now.minusDays(70),
                now.minusDays(60), now.minusDays(55), BorrowingRecord.BorrowStatus.RETURNED, 5.0);
        BorrowingRecord second = analyticsLoan(firstBook, member, now.minusDays(40),
                now.minusDays(30), now.minusDays(25), BorrowingRecord.BorrowStatus.RETURNED, 2.0);
        BorrowingRecord third = analyticsLoan(secondBook, member, now.minusDays(10),
                now.minusDays(2), null, BorrowingRecord.BorrowStatus.BORROWED, 0.0);
        borrowingRepository.saveAllAndFlush(List.of(first, second, third));

        java.time.LocalDateTime from = now.minusDays(90);
        java.time.LocalDateTime until = now.plusDays(1);
        Page<BorrowingRecord> firstPage = borrowingRepository.findReportBorrowingsPage(
                from, until, category, null, PageRequest.of(0, 2));
        Page<BorrowingRecord> secondPage = borrowingRepository.findReportBorrowingsPage(
                from, until, category, null, PageRequest.of(1, 2));

        assertThat(firstPage.getTotalElements()).isEqualTo(3);
        assertThat(firstPage.getContent()).hasSize(2);
        assertThat(secondPage.getContent()).hasSize(1);
        assertThat(borrowingRepository.findPopularBookAggregates(from, until, category, null,
                PageRequest.of(0, 5)))
                .first().satisfies(row -> {
                    assertThat(row.getLabel()).isEqualTo(firstBookTitle);
                    assertThat(row.getTotal()).isEqualTo(2L);
                });
        assertThat(borrowingRepository.findActiveMemberAggregates(from, until, category, null,
                PageRequest.of(0, 5))).first().satisfies(row -> {
                    assertThat(row.getLabel()).contains(member.getFirstName(), member.getLastName());
                    assertThat(row.getTotal()).isEqualTo(3L);
                });
        assertThat(borrowingRepository.findMonthlyBorrowingAggregates(from, until, category, null)
                .stream().mapToLong(row -> row.getTotal()).sum()).isEqualTo(3L);
        assertThat(borrowingRepository.findMonthlyReturnAggregates(from, until, category)
                .stream().mapToLong(row -> row.getTotal()).sum()).isEqualTo(2L);
        assertThat(borrowingRepository.findMonthlyOverdueAggregates(from, until, category)
                .stream().mapToLong(row -> row.getTotal()).sum()).isEqualTo(1L);
        assertThat(borrowingRepository.countReportOverdueLoans(from, until, category)).isEqualTo(1L);
        assertThat(borrowingRepository.sumReportFines(from, until, category, null)).isEqualTo(7.0);
    }

    private BorrowingRecord analyticsLoan(Book book, Member member,
            java.time.LocalDateTime borrowed, java.time.LocalDateTime due,
            java.time.LocalDateTime returned, BorrowingRecord.BorrowStatus status, Double fine) {
        BorrowingRecord record = new BorrowingRecord();
        record.setBook(book);
        record.setMember(member);
        record.setBorrowDate(borrowed);
        record.setDueDate(due);
        record.setReturnDate(returned);
        record.setStatus(status);
        record.setFine(fine);
        return record;
    }


    @Test
    void auditSearchFiltersAreExecutedInPostgreSqlAndRemainReadOnly() {
        String actor = "audit-search-" + UUID.randomUUID().toString().substring(0, 8);
        AuditLog event = new AuditLog();
        event.setActor(actor);
        event.setAction("UPDATE");
        event.setEntityType("BOOK");
        event.setEntityId("audit-test-42");
        event.setBeforeSummary("title=Old");
        event.setAfterSummary("title=New");
        event.setOccurredAt(java.time.LocalDateTime.now().minusDays(1));
        auditLogRepository.save(event);

        Page<AuditLog> matches = auditLogRepository.search(
                java.time.LocalDateTime.now().minusDays(2),
                java.time.LocalDateTime.now(),
                actor, "UPDATE", "BOOK", "audit-test-42",
                PageRequest.of(0, 10));

        assertThat(matches.getTotalElements()).isEqualTo(1);
        assertThat(matches.getContent()).extracting(AuditLog::getActor).containsExactly(actor);
        Page<AuditLog> unfiltered = auditLogRepository.search(null, null, null, null, null, null, PageRequest.of(0, 10));
        assertThat(unfiltered.getTotalElements()).isGreaterThanOrEqualTo(1);
        assertThat(java.util.Arrays.stream(AuditLogRepository.class.getMethods())
                .map(java.lang.reflect.Method::getName))
                .noneMatch(name -> name.startsWith("delete") || name.startsWith("update"));
    }


    @Test
    void approvedShelfReconciliationAdjustsAvailableAndTotalWithoutTouchingAllocatedCopies() {
        Book book = createBook("Shelf Reconciliation Integration", 5, 3);
        SecurityContextHolder.getContext().setAuthentication(
                new TestingAuthenticationToken("reconciliation-admin", "test", "ROLE_ADMIN"));
        try {
            InventoryReconciliation draft = inventoryReconciliationService.createDraft(
                    book.getId(), 1, "Cycle count identified two missing shelf copies", "reconciliation-admin");
            assertThat(draft.getVariance()).isEqualTo(-2);
            inventoryReconciliationService.submit(draft.getId(), "reconciliation-admin");
            InventoryReconciliation approved = inventoryReconciliationService.approve(
                    draft.getId(), "reconciliation-admin");

            Book reloaded = bookRepository.findById(book.getId()).orElseThrow();
            assertThat(approved.getStatus()).isEqualTo(InventoryReconciliation.Status.APPROVED);
            assertThat(approved.getInventoryMovement()).isNotNull();
            assertThat(reloaded.getTotalCopies()).isEqualTo(3);
            assertThat(reloaded.getAvailableCopies()).isEqualTo(1);
            assertThat(reloaded.getTotalCopies() - reloaded.getAvailableCopies()).isEqualTo(2);
            assertThat(approved.getInventoryMovement().getReason()).isEqualTo(InventoryMovement.Reason.CORRECTION);
            assertThat(approved.getInventoryMovement().getQuantityDelta()).isEqualTo(-2);
            assertThat(inventoryReconciliationRepository.findById(draft.getId()).orElseThrow().getStatus())
                    .isEqualTo(InventoryReconciliation.Status.APPROVED);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void reservationQueuePositionsAreBatchedFifoAndReservationListsArePagedInPostgreSql() {
        Book book = createBook("Batched Reservation Queue", 1, 0);
        Member member = createMember("batched.queue");
        java.time.LocalDateTime sameTimestamp = java.time.LocalDateTime.now().minusHours(1);

        List<BookReservation> reservations = java.util.stream.IntStream.rangeClosed(1, 3).mapToObj(index -> {
            BookReservation reservation = new BookReservation();
            reservation.setBook(book);
            reservation.setMember(member);
            reservation.setStatus(BookReservation.ReservationStatus.WAITING);
            reservation.setCreatedAt(sameTimestamp);
            return reservation;
        }).toList();
        List<BookReservation> saved = reservationRepository.saveAllAndFlush(reservations);

        List<BookReservationRepository.QueuePositionProjection> positions =
                reservationRepository.findWaitingQueuePositions(
                        saved.stream().map(BookReservation::getId).toList());
        java.util.Map<Long, Integer> positionById = positions.stream().collect(
                java.util.stream.Collectors.toMap(
                        BookReservationRepository.QueuePositionProjection::getReservationId,
                        BookReservationRepository.QueuePositionProjection::getQueuePosition));

        assertThat(positionById).containsEntry(saved.get(0).getId(), 1)
                .containsEntry(saved.get(1).getId(), 2)
                .containsEntry(saved.get(2).getId(), 3);

        Page<BookReservation> memberPage = reservationRepository
                .findByMemberIdOrderByCreatedAtDescIdDesc(member.getId(), PageRequest.of(0, 1));
        assertThat(memberPage.getContent()).hasSize(1);
        assertThat(memberPage.getTotalElements()).isEqualTo(3);
        assertThat(memberPage.getTotalPages()).isEqualTo(3);

        Page<BookReservation> staffPage = reservationRepository
                .findAllByOrderByCreatedAtAscIdAsc(PageRequest.of(0, 2));
        assertThat(staffPage.getContent()).hasSize(2);
        assertThat(staffPage.getTotalElements()).isGreaterThanOrEqualTo(3);
    }

    @Test
    void reservationQueuePersistsFifoOrderAndExpiredReadyReservations() {
        Book book = new Book();
        book.setTitle("Reservation Queue Integration");
        book.setAuthor("Queue Author");
        book.setIsbn("9780000099901");
        book.setTotalCopies(2);
        book.setAvailableCopies(0);
        book = bookRepository.save(book);

        Member firstMember = new Member();
        firstMember.setFirstName("Queue");
        firstMember.setLastName("First");
        firstMember.setEmail("queue.first@example.test");
        firstMember.setPhone("+254700009991");
        firstMember = memberRepository.save(firstMember);

        Member secondMember = new Member();
        secondMember.setFirstName("Queue");
        secondMember.setLastName("Second");
        secondMember.setEmail("queue.second@example.test");
        secondMember.setPhone("+254700009992");
        secondMember = memberRepository.save(secondMember);

        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        BookReservation first = new BookReservation();
        first.setBook(book);
        first.setMember(firstMember);
        first.setStatus(BookReservation.ReservationStatus.WAITING);
        first.setCreatedAt(now.minusMinutes(2));
        reservationRepository.save(first);

        BookReservation second = new BookReservation();
        second.setBook(book);
        second.setMember(secondMember);
        second.setStatus(BookReservation.ReservationStatus.READY);
        second.setCreatedAt(now.minusMinutes(1));
        second.setReadyAt(now.minusDays(4));
        second.setExpiresAt(now.minusDays(1));
        reservationRepository.save(second);

        List<BookReservation> queue = reservationRepository
                .findByBookIdOrderByCreatedAtAscIdAsc(book.getId());
        assertThat(queue).extracting(r -> r.getMember().getId())
                .containsExactly(firstMember.getId(), secondMember.getId());

        List<BookReservation> expired = reservationRepository.findExpiredReadyReservationsForBook(
                book.getId(), BookReservation.ReservationStatus.READY, now);
        assertThat(expired).extracting(BookReservation::getId).containsExactly(second.getId());
    }


    @Test
    void concurrentSerialIssueReceiptsAreSerializedAndAuditedOnce() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        SerialSubscription subscription = serialsService.createSubscription(
                new SerialsService.SubscriptionRequest("Concurrent serial " + suffix, null, null, null,
                        java.time.LocalDate.now(), null, SerialSubscription.Frequency.MONTHLY));
        var issue = serialsService.scheduleIssue(subscription.getId(),
                new SerialsService.IssueRequest("2026-" + suffix, java.time.LocalDate.now()));

        long successes = runTwoConcurrently(() -> serialsService.receiveIssue(
                subscription.getId(), issue.getId(), java.time.LocalDate.now()));

        String persistedStatus = jdbcTemplate.queryForObject(
                "SELECT status FROM serial_issues WHERE id = ?", String.class, issue.getId());
        Integer receiptAuditCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_logs WHERE action = ? AND entity_type = ? AND entity_id = ?",
                Integer.class, "SERIAL_ISSUE_RECEIVED", "SERIAL_ISSUE", issue.getId().toString());

        assertThat(successes).isEqualTo(1);
        assertThat(persistedStatus).isEqualTo("RECEIVED");
        assertThat(receiptAuditCount).isEqualTo(1);
    }

    @Test
    void concurrentInventoryAdjustmentsAreSerializedAndAudited() throws Exception {
        Book book = createBook("Concurrent Inventory Adjustment", 3, 3);

        long successes = runTwoConcurrently(() -> inventoryService.adjustStock(
                book.getId(), 1, InventoryMovement.Reason.PURCHASE,
                "integration-admin", "PO-CONCURRENT"));

        Book reloaded = bookRepository.findById(book.getId()).orElseThrow();
        assertThat(successes).isEqualTo(2);
        assertThat(reloaded.getTotalCopies()).isEqualTo(5);
        assertThat(reloaded.getAvailableCopies()).isEqualTo(5);
        assertThat(inventoryMovementRepository.findByBookIdOrderByOccurredAtDescIdDesc(
                book.getId(), PageRequest.of(0, 10)).getContent())
                .extracting(InventoryMovement::getQuantityDelta)
                .containsExactly(1, 1);
    }

    @Test
    void concurrentBorrowRequestsCannotOverIssueTheLastCopy() throws Exception {
        Book book = createBook("Concurrent Borrow", 1, 1);
        Member member = createMember("concurrent.borrow");

        long successes = runTwoConcurrently(() -> borrowingService.borrowBook(book.getId(), member.getId()));

        assertThat(successes).isEqualTo(1);
        Book reloaded = bookRepository.findById(book.getId()).orElseThrow();
        assertThat(reloaded.getAvailableCopies()).isZero();
        assertThat(borrowingRepository.findByBookId(book.getId()).stream()
                .filter(record -> record.getStatus() == BorrowingRecord.BorrowStatus.BORROWED))
                .hasSize(1);
    }

    @Test
    void concurrentReturnsRestoreInventoryOnlyOnce() throws Exception {
        Book book = createBook("Concurrent Return", 1, 1);
        Member member = createMember("concurrent.return");
        BorrowingRecord loan = borrowingService.borrowBook(book.getId(), member.getId());

        long successes = runTwoConcurrently(() -> borrowingService.returnBook(loan.getId()));

        assertThat(successes).isEqualTo(1);
        assertThat(bookRepository.findById(book.getId()).orElseThrow().getAvailableCopies()).isEqualTo(1);
        assertThat(borrowingRepository.findById(loan.getId()).orElseThrow().getStatus())
                .isEqualTo(BorrowingRecord.BorrowStatus.RETURNED);
    }

    @Test
    void concurrentRenewalsCannotExtendTheSameLoanTwice() throws Exception {
        Book book = createBook("Concurrent Renewal", 1, 1);
        Member member = createMember("concurrent.renewal");
        BorrowingRecord loan = borrowingService.borrowBook(book.getId(), member.getId());
        java.time.LocalDateTime originalDueDate = loan.getDueDate();

        long successes = runTwoConcurrently(() -> borrowingService.renewBook(loan.getId()));

        BorrowingRecord renewed = borrowingRepository.findById(loan.getId()).orElseThrow();
        assertThat(successes).isEqualTo(1);
        assertThat(renewed.getRenewalCount()).isEqualTo(1);
        assertThat(renewed.getDueDate()).isAfter(originalDueDate);
    }

    @Test
    void concurrentReservationsForSameMemberAndBookCreateOnlyOneActiveHold() throws Exception {
        Book book = createBook("Concurrent Reservation", 1, 1);
        Member member = createMember("concurrent.reservation");

        long successes = runTwoConcurrently(() ->
                reservationService.reserveBook(book.getId(), member.getId()));

        List<BookReservation> reservations = reservationRepository
                .findByBookIdOrderByCreatedAtAscIdAsc(book.getId());
        assertThat(successes).isEqualTo(1);
        assertThat(reservations).filteredOn(reservation ->
                reservation.getStatus() == BookReservation.ReservationStatus.READY
                        || reservation.getStatus() == BookReservation.ReservationStatus.WAITING)
                .hasSize(1);
        assertThat(bookRepository.findById(book.getId()).orElseThrow().getAvailableCopies()).isZero();
    }

    @Test
    void concurrentReservationsByDifferentMembersCannotClaimTheLastCopyTwice() throws Exception {
        Book book = createBook("Concurrent Last-Copy Reservation", 1, 1);
        Member firstMember = createMember("concurrent.reservation.first");
        Member secondMember = createMember("concurrent.reservation.second");

        java.util.concurrent.atomic.AtomicInteger memberSequence =
                new java.util.concurrent.atomic.AtomicInteger();
        long successes = runTwoConcurrently(() -> {
            // Each request is independent: both members may reserve, but only one
            // may receive the single available copy immediately.
            Long memberId = memberSequence.getAndIncrement() == 0
                    ? firstMember.getId() : secondMember.getId();
            reservationService.reserveBook(book.getId(), memberId);
        });

        List<BookReservation> reservations = reservationRepository
                .findByBookIdOrderByCreatedAtAscIdAsc(book.getId());
        assertThat(successes).isEqualTo(2);
        assertThat(reservations).hasSize(2);
        assertThat(reservations).filteredOn(reservation ->
                reservation.getStatus() == BookReservation.ReservationStatus.READY)
                .hasSize(1);
        assertThat(reservations).filteredOn(reservation ->
                reservation.getStatus() == BookReservation.ReservationStatus.WAITING)
                .hasSize(1);
        assertThat(bookRepository.findById(book.getId()).orElseThrow().getAvailableCopies()).isZero();
    }

    @Test
    void concurrentAdministratorDemotionsCannotRemoveTheLastEnabledAdministrator() throws Exception {
        LibraryUser bootstrapAdmin = libraryUserRepository.findByUsernameIgnoreCase("integration-admin").orElseThrow();
        bootstrapAdmin.setEnabled(false);
        libraryUserRepository.saveAndFlush(bootstrapAdmin);

        LibraryUser first = createAdministrator("concurrent-admin-first");
        LibraryUser second = createAdministrator("concurrent-admin-second");
        AtomicInteger transition = new AtomicInteger();

        long successfulTransitions = runTwoConcurrently(() -> {
            if (transition.getAndIncrement() == 0) {
                libraryUserService.updateRole(first.getId(), LibraryUser.Role.LIBRARIAN, "root-operator");
            } else {
                libraryUserService.setEnabled(second.getId(), false, "root-operator");
            }
        });

        assertThat(successfulTransitions).isEqualTo(1);
        assertThat(libraryUserRepository.countByRoleAndEnabledTrue(LibraryUser.Role.ADMIN)).isEqualTo(1);
        List<LibraryUser> remainingAdmins = libraryUserRepository.findAll().stream()
                .filter(user -> user.getRole() == LibraryUser.Role.ADMIN && user.isEnabled())
                .toList();
        assertThat(remainingAdmins).hasSize(1);
    }

    @Test
    void concurrentDigitalRightsReviewsAreSerializedAndAudited() throws Exception {
        DigitalTitle title = new DigitalTitle();
        title.setTitle("Concurrent rights review " + UUID.randomUUID());
        title.setAuthor("Integration Author");
        title.setFormat(DigitalTitle.Format.PDF);
        title.setRightsStatus(DigitalTitle.RightsStatus.PUBLIC_DOMAIN);
        title.setRightsEvidenceUrl("https://rights.example.org/concurrent-review");
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.PENDING);
        title.setActive(true);
        title = digitalTitleRepository.saveAndFlush(title);
        Long titleId = title.getId();

        AtomicInteger reviewSequence = new AtomicInteger();
        long successfulReviews = runTwoConcurrently(() -> {
            if (reviewSequence.getAndIncrement() == 0) {
                digitalRightsReviewService.review(titleId,
                        DigitalTitle.RightsReviewStatus.APPROVED, null, "reviewer-approve");
            } else {
                digitalRightsReviewService.review(titleId,
                        DigitalTitle.RightsReviewStatus.REJECTED, "Evidence requires correction",
                        "reviewer-reject");
            }
        });

        DigitalTitle reviewed = digitalTitleRepository.findById(titleId).orElseThrow();
        assertThat(successfulReviews).isEqualTo(2);
        assertThat(reviewed.getRightsReviewStatus())
                .isIn(DigitalTitle.RightsReviewStatus.APPROVED, DigitalTitle.RightsReviewStatus.REJECTED);
        if (reviewed.getRightsReviewStatus() == DigitalTitle.RightsReviewStatus.APPROVED) {
            assertThat(reviewed.getRightsReviewedBy()).isEqualTo("reviewer-approve");
            assertThat(reviewed.getRightsReviewNotes()).isNull();
        } else {
            assertThat(reviewed.getRightsReviewedBy()).isEqualTo("reviewer-reject");
            assertThat(reviewed.getRightsReviewNotes()).isEqualTo("Evidence requires correction");
        }

        Integer reviewAuditCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_logs WHERE action IN (?, ?) AND entity_type = ? AND entity_id = ?",
                Integer.class, "DIGITAL_RIGHTS_APPROVED", "DIGITAL_RIGHTS_REJECTED",
                "DIGITAL_TITLE", titleId.toString());
        assertThat(reviewAuditCount).isEqualTo(2);
    }

    @Test
    void digitalOnlyReaderCanBorrowAndReturnLicensedTitleWithoutPhysicalMembership() {
        LibraryUser account = new LibraryUser();
        account.setUsername("digital-only-" + UUID.randomUUID());
        account.setPassword("integration-test-password-hash");
        account.setRole(LibraryUser.Role.MEMBER);
        account.setEmail("digital-only-" + UUID.randomUUID() + "@example.test");
        account.setEmailVerified(true);
        account.setEnabled(true);
        account = libraryUserRepository.saveAndFlush(account);

        DigitalTitle title = new DigitalTitle();
        title.setTitle("Digital-only licensed integration title");
        title.setAuthor("Integration Author");
        title.setFormat(DigitalTitle.Format.PDF);
        title.setRightsStatus(DigitalTitle.RightsStatus.LIBRARY_LICENSED);
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.APPROVED);
        title.setRightsEvidenceUrl("https://rights.example.org/licences/digital-only");
        title.setLoanPeriodDays(7);
        title.setMaxConcurrentReaders(1);
        title.setStorageKey("digital-titles/integration/digital-only.pdf");
        title.setStoredContentType("application/pdf");
        title.setStoredContentLength(1024L);
        title.setActive(true);
        title = digitalTitleRepository.saveAndFlush(title);

        com.example.librarymanagementsystem.model.DigitalLoan loan =
                digitalLoanService.borrow(account.getUsername(), title.getId());

        assertThat(loan.getMember()).isNull();
        assertThat(loan.getLibraryUser().getId()).isEqualTo(account.getId());
        assertThat(digitalLoanRepository.countActiveForTitle(
                title.getId(), java.time.LocalDateTime.now())).isEqualTo(1);

        com.example.librarymanagementsystem.model.DigitalLoan returned =
                digitalLoanService.returnLoan(account.getUsername(), loan.getId());

        assertThat(returned.getStatus())
                .isEqualTo(com.example.librarymanagementsystem.model.DigitalLoan.Status.RETURNED);
        assertThat(returned.getReturnedAt()).isNotNull();
        assertThat(digitalLoanRepository.countActiveForTitle(
                title.getId(), java.time.LocalDateTime.now())).isZero();
    }

    @Test
    void expiredActiveDigitalLoanDoesNotConsumeSeatOrBlockReborrowing() {
        Member member = createMember("expired.digital.loan.member");
        String username = createMemberPortalUser(member, "expired-digital-loan");
        DigitalTitle title = new DigitalTitle();
        title.setTitle("Expired loan integration title");
        title.setAuthor("Integration Author");
        title.setFormat(DigitalTitle.Format.PDF);
        title.setRightsStatus(DigitalTitle.RightsStatus.LIBRARY_LICENSED);
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.APPROVED);
        title.setRightsEvidenceUrl("https://rights.example.org/licences/expired-title");
        title.setLoanPeriodDays(7);
        title.setMaxConcurrentReaders(1);
        title.setStorageKey("digital-titles/integration/expired.pdf");
        title.setStoredContentType("application/pdf");
        title.setStoredContentLength(1024L);
        title.setActive(true);
        title = digitalTitleRepository.saveAndFlush(title);

        com.example.librarymanagementsystem.model.DigitalLoan expired =
                new com.example.librarymanagementsystem.model.DigitalLoan();
        expired.setDigitalTitle(title);
        expired.setMember(member);
        expired.setStatus(com.example.librarymanagementsystem.model.DigitalLoan.Status.ACTIVE);
        expired.setBorrowedAt(java.time.LocalDateTime.now().minusDays(8));
        expired.setDueAt(java.time.LocalDateTime.now().minusDays(1));
        digitalLoanRepository.saveAndFlush(expired);

        assertThat(digitalLoanRepository.countActiveForTitle(
                title.getId(), java.time.LocalDateTime.now())).isZero();
        assertThat(digitalLoanRepository.findActiveForMemberAndTitle(
                title.getId(), member.getId(), java.time.LocalDateTime.now())).isEmpty();

        com.example.librarymanagementsystem.model.DigitalLoan replacement =
                digitalLoanService.borrow(username, title.getId());

        assertThat(replacement.getId()).isNotNull();
        assertThat(replacement.getStatus())
                .isEqualTo(com.example.librarymanagementsystem.model.DigitalLoan.Status.ACTIVE);
        assertThat(digitalLoanRepository.countActiveForTitle(
                title.getId(), java.time.LocalDateTime.now())).isEqualTo(1);
    }

    @Test
    void digitalOnlyReadersCanPersistPrivateProgressAndBookmarksWithoutPhysicalMembers() {
        LibraryUser first = createDigitalOnlyReader("reading-state-first");
        LibraryUser second = createDigitalOnlyReader("reading-state-second");

        DigitalTitle pdf = new DigitalTitle();
        pdf.setTitle("Digital-only reading-state PDF");
        pdf.setAuthor("Integration Author");
        pdf.setFormat(DigitalTitle.Format.PDF);
        pdf.setRightsStatus(DigitalTitle.RightsStatus.PUBLIC_DOMAIN);
        pdf.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.APPROVED);
        pdf.setRightsEvidenceUrl("https://rights.example.org/public-domain/reading-state-pdf");
        pdf.setStorageKey("digital-titles/integration/reading-state.pdf");
        pdf.setStoredContentType("application/pdf");
        pdf.setStoredContentLength(2048L);
        pdf.setActive(true);
        pdf = digitalTitleRepository.saveAndFlush(pdf);

        DigitalTitle epub = new DigitalTitle();
        epub.setTitle("Digital-only reading-state EPUB");
        epub.setAuthor("Integration Author");
        epub.setFormat(DigitalTitle.Format.EPUB);
        epub.setRightsStatus(DigitalTitle.RightsStatus.OPEN_ACCESS);
        epub.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.APPROVED);
        epub.setRightsEvidenceUrl("https://rights.example.org/open-access/reading-state-epub");
        epub.setStorageKey("digital-titles/integration/reading-state.epub");
        epub.setStoredContentType("application/epub+zip");
        epub.setStoredContentLength(4096L);
        epub.setActive(true);
        epub = digitalTitleRepository.saveAndFlush(epub);

        assertThat(digitalReadingProgressService.savePage(first.getUsername(), pdf.getId(), 8)).isEqualTo(8);
        assertThat(digitalReadingProgressService.getPage(first.getUsername(), pdf.getId())).isEqualTo(8);
        assertThat(digitalReadingProgressService.getPage(second.getUsername(), pdf.getId())).isEqualTo(1);

        com.example.librarymanagementsystem.model.DigitalBookmark pdfBookmark =
                digitalBookmarkService.create(first.getUsername(), pdf.getId(), 8, "Private PDF bookmark");
        assertThat(pdfBookmark.getMember()).isNull();
        assertThat(pdfBookmark.getLibraryUser().getId()).isEqualTo(first.getId());
        assertThat(digitalBookmarkService.list(first.getUsername(), pdf.getId())).hasSize(1);
        assertThat(digitalBookmarkService.list(second.getUsername(), pdf.getId())).isEmpty();

        String cfi = "epubcfi(/6/4[chapter01]!/4/2/14)";
        assertThat(digitalReadingProgressService.saveEpubLocation(first.getUsername(), epub.getId(), cfi))
                .isEqualTo(cfi);
        assertThat(digitalReadingProgressService.getEpubLocation(first.getUsername(), epub.getId()))
                .isEqualTo(cfi);
        com.example.librarymanagementsystem.model.DigitalBookmark epubBookmark =
                digitalBookmarkService.createEpub(first.getUsername(), epub.getId(), cfi, "Private EPUB bookmark");
        assertThat(epubBookmark.getLibraryUser().getId()).isEqualTo(first.getId());
        assertThat(digitalBookmarkService.listEpub(first.getUsername(), epub.getId())).hasSize(1);
        assertThat(digitalBookmarkService.listEpub(second.getUsername(), epub.getId())).isEmpty();
    }

    @Test
    void expiredActiveDigitalLoanCannotAuthorizeBookmarksOrReadingProgress() {
        Member member = createMember("expired.digital.reader.member");
        String username = createMemberPortalUser(member, "expired-digital-reader");
        DigitalTitle title = new DigitalTitle();
        title.setTitle("Expired reader entitlement title");
        title.setAuthor("Integration Author");
        title.setFormat(DigitalTitle.Format.PDF);
        title.setRightsStatus(DigitalTitle.RightsStatus.LIBRARY_LICENSED);
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.APPROVED);
        title.setRightsEvidenceUrl("https://rights.example.org/licences/expired-reader-title");
        title.setLoanPeriodDays(7);
        title.setMaxConcurrentReaders(1);
        title.setStorageKey("digital-titles/integration/expired-reader.pdf");
        title.setStoredContentType("application/pdf");
        title.setStoredContentLength(1024L);
        title.setActive(true);
        title = digitalTitleRepository.saveAndFlush(title);

        com.example.librarymanagementsystem.model.DigitalLoan expired =
                new com.example.librarymanagementsystem.model.DigitalLoan();
        expired.setDigitalTitle(title);
        expired.setMember(member);
        expired.setStatus(com.example.librarymanagementsystem.model.DigitalLoan.Status.ACTIVE);
        expired.setBorrowedAt(java.time.LocalDateTime.now().minusDays(8));
        expired.setDueAt(java.time.LocalDateTime.now().minusDays(1));
        digitalLoanRepository.saveAndFlush(expired);

        Long titleId = title.getId();
        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> digitalBookmarkService.list(username, titleId))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("active digital loan");
        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> digitalBookmarkService.create(username, titleId, 2, "Expired access"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("active digital loan");
        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> digitalReadingProgressService.getPage(username, titleId))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("active digital loan");
        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> digitalReadingProgressService.savePage(username, titleId, 2))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("active digital loan");

        assertThat(digitalLoanRepository.findActiveForMemberAndTitle(
                titleId, member.getId(), java.time.LocalDateTime.now())).isEmpty();
    }

    @Test
    void rejectedRightsRevokeExistingDigitalLoanReaderEntitlementsInPostgreSql() {
        Member member = createMember("revoked.digital.rights.member");
        String username = createMemberPortalUser(member, "revoked-digital-rights");
        DigitalTitle title = new DigitalTitle();
        title.setTitle("Rights revocation integration title");
        title.setAuthor("Integration Author");
        title.setFormat(DigitalTitle.Format.PDF);
        title.setRightsStatus(DigitalTitle.RightsStatus.LIBRARY_LICENSED);
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.APPROVED);
        title.setRightsEvidenceUrl("https://rights.example.org/licences/revocation-test");
        title.setLoanPeriodDays(7);
        title.setMaxConcurrentReaders(1);
        title.setStorageKey("digital-titles/integration/rights-revocation.pdf");
        title.setStoredContentType("application/pdf");
        title.setStoredContentLength(1024L);
        title.setActive(true);
        title = digitalTitleRepository.saveAndFlush(title);
        Long titleId = title.getId();

        com.example.librarymanagementsystem.model.DigitalLoan activeLoan =
                new com.example.librarymanagementsystem.model.DigitalLoan();
        activeLoan.setDigitalTitle(title);
        activeLoan.setMember(member);
        activeLoan.setStatus(com.example.librarymanagementsystem.model.DigitalLoan.Status.ACTIVE);
        activeLoan.setBorrowedAt(java.time.LocalDateTime.now().minusDays(1));
        activeLoan.setDueAt(java.time.LocalDateTime.now().plusDays(6));
        digitalLoanRepository.saveAndFlush(activeLoan);

        digitalBookmarkService.create(username, titleId, 5, "Before rights revocation");
        digitalReadingProgressService.savePage(username, titleId, 5);

        digitalRightsReviewService.review(titleId, DigitalTitle.RightsReviewStatus.REJECTED,
                "The distribution licence has been revoked.", "integration-admin");

        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> digitalContentService.openForMember(titleId, username))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("rights");
        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> digitalBookmarkService.list(username, titleId))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Bookmarks are unavailable");
        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> digitalBookmarkService.create(username, titleId, 6, "After revocation"))
                .isInstanceOf(IllegalStateException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> digitalReadingProgressService.getPage(username, titleId))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Reading progress is unavailable");
        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> digitalReadingProgressService.savePage(username, titleId, 6))
                .isInstanceOf(IllegalStateException.class);

        assertThat(digitalLoanRepository.findActiveForMemberAndTitle(
                titleId, member.getId(), java.time.LocalDateTime.now())).isPresent();
        assertThat(digitalTitleRepository.findById(titleId).orElseThrow().getRightsReviewStatus())
                .isEqualTo(DigitalTitle.RightsReviewStatus.REJECTED);
    }

    @Test
    void concurrentLicensedDigitalLoansRespectTheConfiguredReaderLimit() throws Exception {
        Member firstMember = createMember("concurrent.digital.loan.first");
        Member secondMember = createMember("concurrent.digital.loan.second");
        String firstUsername = createMemberPortalUser(firstMember, "digital-loan-first");
        String secondUsername = createMemberPortalUser(secondMember, "digital-loan-second");

        DigitalTitle title = new DigitalTitle();
        title.setTitle("Concurrent licensed digital title");
        title.setAuthor("Integration Author");
        title.setFormat(DigitalTitle.Format.PDF);
        title.setRightsStatus(DigitalTitle.RightsStatus.LIBRARY_LICENSED);
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.APPROVED);
        title.setRightsEvidenceUrl("https://rights.example.org/licences/concurrent-title");
        title.setLoanPeriodDays(7);
        title.setMaxConcurrentReaders(1);
        title.setStorageKey("digital-titles/integration/concurrent.pdf");
        title.setStoredContentType("application/pdf");
        title.setStoredContentLength(1024L);
        title.setActive(true);
        title = digitalTitleRepository.saveAndFlush(title);
        Long titleId = title.getId();

        java.util.concurrent.atomic.AtomicInteger userSequence = new java.util.concurrent.atomic.AtomicInteger();
        long successfulLoans = runTwoConcurrently(() -> {
            String username = userSequence.getAndIncrement() == 0 ? firstUsername : secondUsername;
            digitalLoanService.borrow(username, titleId);
        });

        assertThat(successfulLoans).isEqualTo(1);
        assertThat(digitalLoanRepository.countActiveForTitle(titleId, java.time.LocalDateTime.now())).isEqualTo(1);
    }

    @Test
    void concurrentReservationCancellationAndCollectionHaveOnlyOneWinner() throws Exception {
        Book book = createBook("Concurrent Reservation Terminal Actions", 1, 1);
        Member member = createMember("concurrent.reservation.terminal");
        BookReservation reservation = reservationService.reserveBook(book.getId(), member.getId());
        java.util.concurrent.atomic.AtomicInteger actionSequence =
                new java.util.concurrent.atomic.AtomicInteger();

        long successes = runTwoConcurrently(() -> {
            if (actionSequence.getAndIncrement() == 0) {
                reservationService.cancelReservation(reservation.getId(), member.getId());
            } else {
                reservationService.collectReservation(reservation.getId());
            }
        });

        BookReservation finalReservation = reservationRepository.findById(reservation.getId()).orElseThrow();
        long activeLoans = borrowingRepository.findByBookId(book.getId()).stream()
                .filter(record -> record.getMember().getId().equals(member.getId())
                        && record.getStatus() == BorrowingRecord.BorrowStatus.BORROWED)
                .count();
        int availableCopies = bookRepository.findById(book.getId()).orElseThrow().getAvailableCopies();

        assertThat(successes).isEqualTo(1);
        assertThat(finalReservation.getStatus()).isIn(
                BookReservation.ReservationStatus.CANCELLED,
                BookReservation.ReservationStatus.COLLECTED);
        if (finalReservation.getStatus() == BookReservation.ReservationStatus.CANCELLED) {
            assertThat(activeLoans).isZero();
            assertThat(availableCopies).isEqualTo(1);
        } else {
            assertThat(activeLoans).isEqualTo(1);
            assertThat(availableCopies).isZero();
        }
    }

    @Test
    void concurrentCollectionOfSameReadyReservationCreatesOnlyOneLoan() throws Exception {
        Book book = createBook("Concurrent Reservation Collection", 1, 1);
        Member member = createMember("concurrent.reservation.collection");
        BookReservation reservation = reservationService.reserveBook(book.getId(), member.getId());

        assertThat(reservation.getStatus()).isEqualTo(BookReservation.ReservationStatus.READY);

        long successes = runTwoConcurrently(() ->
                reservationService.collectReservation(reservation.getId()));

        BookReservation reloadedReservation = reservationRepository.findById(reservation.getId()).orElseThrow();
        List<BorrowingRecord> loans = borrowingRepository.findByBookId(book.getId()).stream()
                .filter(record -> record.getMember().getId().equals(member.getId())
                        && record.getStatus() == BorrowingRecord.BorrowStatus.BORROWED)
                .toList();

        assertThat(successes).isEqualTo(1);
        assertThat(reloadedReservation.getStatus()).isEqualTo(BookReservation.ReservationStatus.COLLECTED);
        assertThat(loans).hasSize(1);
        assertThat(bookRepository.findById(book.getId()).orElseThrow().getAvailableCopies()).isZero();
    }

    @Test
    void concurrentReceivingOfSamePurchaseOrderLineCannotDoubleCountStockOrSpend() throws Exception {
        Book book = createBook("Concurrent Purchase Receipt", 0, 0);
        var supplier = acquisitionService.createSupplier(new AcquisitionService.SupplierRequest(
                "Supplier-" + UUID.randomUUID(), "Contact", "supplier@example.test", "+254700000202", null));
        var fund = acquisitionService.createFund(new AcquisitionService.FundRequest(
                "F-" + UUID.randomUUID().toString().substring(0, 8),
                "Concurrency Fund", new java.math.BigDecimal("100.00"), "KES"));
        var order = acquisitionService.createOrder(new AcquisitionService.OrderRequest(
                "PO-" + UUID.randomUUID().toString().substring(0, 8),
                supplier.getId(), fund.getId(),
                List.of(new AcquisitionService.OrderLineRequest(book.getId(), 1,
                        new java.math.BigDecimal("5.00")))), "integration-admin");
        Long lineId = order.getLines().get(0).getId();
        acquisitionService.approveOrder(order.getId(), "integration-admin");

        long successes = runTwoConcurrently(() ->
                acquisitionService.receiveLine(order.getId(), lineId, 1, "integration-admin"));

        Book reloadedBook = bookRepository.findById(book.getId()).orElseThrow();
        var reloadedFund = acquisitionFundRepository.findById(fund.getId()).orElseThrow();
        assertThat(successes).isEqualTo(1);
        assertThat(reloadedBook.getTotalCopies()).isEqualTo(1);
        assertThat(reloadedBook.getAvailableCopies()).isEqualTo(1);
        assertThat(reloadedFund.getSpentAmount()).isEqualByComparingTo("5.00");
        assertThat(reloadedFund.getCommittedAmount()).isEqualByComparingTo("0.00");
    }

    @Test
    void concurrentFinePaymentsCannotExceedOutstandingBalance() throws Exception {
        Book book = createBook("Concurrent Fine Payment", 1, 1);
        Member member = createMember("concurrent.fine.payment");
        BorrowingRecord loan = new BorrowingRecord();
        loan.setBook(book);
        loan.setMember(member);
        loan.setBorrowDate(java.time.LocalDateTime.now().minusDays(20));
        loan.setDueDate(java.time.LocalDateTime.now().minusDays(5));
        loan.setReturnDate(java.time.LocalDateTime.now());
        loan.setStatus(BorrowingRecord.BorrowStatus.RETURNED);
        loan.setFine(100.00);
        loan = borrowingRepository.saveAndFlush(loan);
        Long loanId = loan.getId();

        long successfulPayments = runTwoConcurrently(() -> {
            try {
                fineLedgerService.recordPayment(loanId, new java.math.BigDecimal("60.00"),
                        null, "integration-admin");
            } catch (IllegalArgumentException expectedOverpayment) {
                throw new IllegalStateException("Another payment consumed the remaining balance.",
                        expectedOverpayment);
            }
        });

        java.math.BigDecimal paid = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(amount), 0) FROM fine_payments WHERE borrowing_id = ?",
                java.math.BigDecimal.class, loanId);
        assertThat(successfulPayments).isEqualTo(1);
        assertThat(paid).isEqualByComparingTo("60.00");
        assertThat(fineLedgerService.outstandingForLoan(loanId)).isEqualByComparingTo("40.00");
    }

    private Book createBook(String title, int totalCopies, int availableCopies) {
        Book book = new Book();
        book.setTitle(title);
        book.setAuthor("Concurrency Integration");
        book.setIsbn(UUID.randomUUID().toString().replace("-", "").substring(0, 13));
        book.setCategory("Concurrency");
        book.setTotalCopies(totalCopies);
        book.setAvailableCopies(availableCopies);
        return bookRepository.saveAndFlush(book);
    }

    private LibraryUser createDigitalOnlyReader(String usernamePrefix) {
        String unique = usernamePrefix + "-" + UUID.randomUUID();
        LibraryUser reader = new LibraryUser();
        reader.setUsername(unique);
        reader.setPassword("integration-test-password-hash");
        reader.setRole(LibraryUser.Role.MEMBER);
        reader.setEmail(unique + "@example.test");
        reader.setEmailVerified(true);
        reader.setEnabled(true);
        return libraryUserRepository.saveAndFlush(reader);
    }

    private String createMemberPortalUser(Member member, String prefix) {
        LibraryUser user = new LibraryUser();
        user.setUsername(prefix + "." + UUID.randomUUID());
        user.setPassword("integration-test-password-hash");
        user.setRole(LibraryUser.Role.MEMBER);
        user.setMember(member);
        user.setEnabled(true);
        return libraryUserRepository.saveAndFlush(user).getUsername();
    }

    private LibraryUser createAdministrator(String usernamePrefix) {
        LibraryUser user = new LibraryUser();
        user.setUsername(usernamePrefix + "." + UUID.randomUUID());
        user.setPassword("integration-test-password-hash");
        user.setRole(LibraryUser.Role.ADMIN);
        user.setEnabled(true);
        return libraryUserRepository.saveAndFlush(user);
    }

    private Member createMember(String emailPrefix) {
        Member member = new Member();
        member.setFirstName("Concurrent");
        member.setLastName("Integration");
        member.setEmail(emailPrefix + "." + UUID.randomUUID() + "@example.test");
        member.setPhone("+254700000001");
        member.setStatus(Member.MembershipStatus.ACTIVE);
        member.setMaxBooksAllowed(5);
        return memberRepository.saveAndFlush(member);
    }

    private long runTwoConcurrently(Runnable operation) throws InterruptedException, ExecutionException, TimeoutException {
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
            } catch (IllegalStateException expectedConflict) {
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

    private boolean indexExists(String indexName) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pg_indexes WHERE schemaname = current_schema() AND indexname = ?",
                Integer.class, indexName);
        return count != null && count == 1;
    }

    private boolean columnExists(String tableName, String columnName) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns "
                        + "WHERE table_schema = current_schema() AND table_name = ? AND column_name = ?",
                Integer.class, tableName, columnName);
        return count != null && count == 1;
    }

    private boolean checkConstraintExists(String constraintName) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.table_constraints "
                        + "WHERE table_schema = current_schema() AND constraint_name = ?",
                Integer.class, constraintName);
        return count != null && count == 1;
    }

    private boolean tableExists(String tableName) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables "
                        + "WHERE table_schema = current_schema() AND table_name = ?",
                Integer.class,
                tableName);
        return count != null && count == 1;
    }
}
