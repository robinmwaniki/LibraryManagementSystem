package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.model.FinePayment;
import com.example.librarymanagementsystem.model.BorrowingRecord;
import com.example.librarymanagementsystem.model.Book;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.model.LibrarySettings;
import com.example.librarymanagementsystem.repository.FinePaymentRepository;
import com.example.librarymanagementsystem.service.LibrarySettingsService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.Optional;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(FineReceiptWebController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class FineReceiptWebControllerAuthorizationTest {
    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private FinePaymentRepository paymentRepository;

    @MockBean
    private LibrarySettingsService librarySettingsService;

    @Test
    void anonymousUsersCannotReadFinePaymentReceipts() throws Exception {
        mockMvc.perform(get("/fines/payments/41/receipt"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(paymentRepository, librarySettingsService);
    }

    @Test
    void membersLibrariansAndHrCannotReadFinePaymentReceipts() throws Exception {
        for (var identity : new org.springframework.test.web.servlet.request.RequestPostProcessor[] {
                user("member").roles("MEMBER"),
                user("librarian").roles("LIBRARIAN"),
                user("hr").roles("HR")
        }) {
            mockMvc.perform(get("/fines/payments/41/receipt").with(identity))
                    .andExpect(status().isForbidden());
        }

        verifyNoInteractions(paymentRepository, librarySettingsService);
    }

    @Test
    void administratorsCanReadFinePaymentReceipts() throws Exception {
        Member member = new Member();
        member.setId(9L);
        member.setFirstName("Test");
        member.setLastName("Member");
        member.setEmail("member@example.org");
        member.setPhone("+254700000000");

        Book book = new Book();
        book.setId(5L);
        book.setTitle("Test Book");

        BorrowingRecord borrowing = new BorrowingRecord();
        borrowing.setId(22L);
        borrowing.setMember(member);
        borrowing.setBook(book);
        borrowing.setDueDate(LocalDateTime.of(2026, 12, 20, 12, 0));

        FinePayment payment = new FinePayment();
        payment.setId(41L);
        payment.setBorrowing(borrowing);
        payment.setAmount(new BigDecimal("125.00"));
        payment.setPaidAt(LocalDateTime.of(2026, 12, 28, 10, 30));
        payment.setRecordedBy("librarian");
        payment.setReference("TEST-REF-41");
        when(paymentRepository.findReceiptById(41L)).thenReturn(Optional.of(payment));
        when(librarySettingsService.getSettings()).thenReturn(new LibrarySettings());

        mockMvc.perform(get("/fines/payments/41/receipt").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("fines/receipt"))
                .andExpect(model().attribute("receiptNumber", "FINE-2026-00000041"));

        verify(paymentRepository).findReceiptById(41L);
        verify(librarySettingsService).getSettings();
        verifyNoMoreInteractions(paymentRepository, librarySettingsService);
    }
}
