package com.example.librarymanagementsystem.config;

import com.example.librarymanagementsystem.model.Book;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.repository.BookRepository;
import com.example.librarymanagementsystem.repository.MemberRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Loads disposable sample catalogue/member records only when explicitly enabled.
 * Outside the dev profile, a second production opt-in is required.
 * Existing records are never overwritten or deleted.
 */
@Component
@ConditionalOnProperty(prefix = "library.sample-data", name = "enabled", havingValue = "true")
public class DevelopmentSampleDataSeeder implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DevelopmentSampleDataSeeder.class);
    private static final String JSON_PLACEHOLDER_URL = "https://jsonplaceholder.typicode.com";

    private static final List<BookSeed> BOOKS = List.of(
            new BookSeed("Effective Java", "Joshua Bloch", "9780134685991", "Addison-Wesley", 2018, "Programming", 4, "A-01-01"),
            new BookSeed("Clean Code", "Robert C. Martin", "9780132350884", "Prentice Hall", 2008, "Software Engineering", 3, "A-01-02"),
            new BookSeed("Design Patterns", "Erich Gamma, Richard Helm, Ralph Johnson, John Vlissides", "9780201633610", "Addison-Wesley", 1994, "Software Engineering", 2, "A-01-03"),
            new BookSeed("The Pragmatic Programmer", "David Thomas and Andrew Hunt", "9780135957059", "Addison-Wesley", 2019, "Programming", 3, "A-01-04"),
            new BookSeed("Clean Architecture", "Robert C. Martin", "9780134494166", "Prentice Hall", 2017, "Software Engineering", 2, "A-01-05"),
            new BookSeed("Introduction to Algorithms", "Thomas H. Cormen, Charles E. Leiserson, Ronald L. Rivest and Clifford Stein", "9780262033848", "MIT Press", 2009, "Computer Science", 2, "A-02-01"),
            new BookSeed("Head First Design Patterns", "Eric Freeman and Elisabeth Robson", "9780596007126", "O'Reilly Media", 2004, "Software Engineering", 2, "A-02-02"),
            new BookSeed("Learning Python", "Mark Lutz", "9781449355739", "O'Reilly Media", 2013, "Programming", 3, "A-02-03"),
            new BookSeed("Sapiens", "Yuval Noah Harari", "9780062316097", "Harper", 2015, "History", 2, "B-01-01"),
            new BookSeed("The Great Gatsby", "F. Scott Fitzgerald", "9780743273565", "Scribner", 2004, "Fiction", 3, "B-01-02")
    );

    private final BookRepository books;
    private final MemberRepository members;
    private final RestClient jsonPlaceholder;
    private final Environment environment;

    public DevelopmentSampleDataSeeder(BookRepository books, MemberRepository members,
                                        RestClient.Builder builder, Environment environment) {
        this.books = books;
        this.environment = environment;
        this.members = members;
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        this.jsonPlaceholder = builder.clone().baseUrl(JSON_PLACEHOLDER_URL)
                .requestFactory(requestFactory).build();
    }

    @Override
    public void run(ApplicationArguments args) {
        boolean developmentProfile = environment.matchesProfiles("dev");
        boolean productionOptIn = environment.getProperty(
                "library.sample-data.allow-production", Boolean.class, false);
        if (!developmentProfile && !productionOptIn) {
            log.warn("Sample data is enabled but production opt-in is absent; no records were inserted.");
            return;
        }
        seedBooks();
        seedMembers();
    }

    private void seedBooks() {
        int inserted = 0;
        for (BookSeed seed : BOOKS) {
            if (books.findByIsbn(seed.isbn()).isPresent()) {
                continue;
            }
            Book book = new Book();
            book.setTitle(seed.title());
            book.setAuthor(seed.author());
            book.setIsbn(seed.isbn());
            book.setPublisher(seed.publisher());
            book.setPublicationYear(seed.publicationYear());
            book.setCategory(seed.category());
            book.setTotalCopies(seed.totalCopies());
            book.setAvailableCopies(seed.totalCopies());
            book.setShelfLocation(seed.shelfLocation());
            books.save(book);
            inserted++;
        }
        log.info("Development sample data: inserted {} books; existing ISBN records were left unchanged.", inserted);
    }

    private void seedMembers() {
        final List<Map<String, Object>> sampleUsers;
        try {
            sampleUsers = jsonPlaceholder.get().uri("/users").retrieve()
                    .body(new ParameterizedTypeReference<>() {});
        } catch (RuntimeException ex) {
            log.warn("Could not retrieve JSONPlaceholder sample members. Book samples are available; members were not imported.", ex);
            return;
        }
        if (sampleUsers == null || sampleUsers.isEmpty()) {
            log.warn("JSONPlaceholder returned no sample users; no sample members were imported.");
            return;
        }

        int inserted = 0;
        for (Map<String, Object> user : sampleUsers) {
            String name = value(user.get("name"));
            String email = value(user.get("email"));
            String phone = value(user.get("phone"));
            if (!StringUtils.hasText(name) || !StringUtils.hasText(email) || !StringUtils.hasText(phone)
                    || members.findByEmail(email).isPresent()) {
                continue;
            }

            String[] nameParts = name.trim().split("\\s+", 2);
            Member member = new Member();
            member.setFirstName(nameParts[0]);
            member.setLastName(nameParts.length > 1 ? nameParts[1] : "Sample");
            member.setEmail(email);
            member.setPhone(phone);
            member.setAddress(formatAddress(user.get("address")));
            member.setStatus(Member.MembershipStatus.ACTIVE);
            member.setMaxBooksAllowed(5);
            member.setEmailRemindersEnabled(false);
            member.setSmsRemindersEnabled(false);
            member.setInAppNotificationsEnabled(true);
            members.save(member);
            inserted++;
        }
        log.info("Development sample data: imported {} JSONPlaceholder members; existing email records were left unchanged.", inserted);
    }

    private String formatAddress(Object rawAddress) {
        if (!(rawAddress instanceof Map<?, ?> address)) {
            return "Sample address";
        }
        return List.of(value(address.get("suite")), value(address.get("street")),
                        value(address.get("city")), value(address.get("zipcode")))
                .stream().filter(StringUtils::hasText).reduce((left, right) -> left + ", " + right)
                .orElse("Sample address");
    }

    private String value(Object raw) {
        return raw instanceof String text ? text.trim() : "";
    }

    private record BookSeed(String title, String author, String isbn, String publisher,
                            int publicationYear, String category, int totalCopies, String shelfLocation) {}
}
