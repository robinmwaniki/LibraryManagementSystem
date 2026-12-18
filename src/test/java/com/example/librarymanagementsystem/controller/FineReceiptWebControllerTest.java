package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.repository.LibraryUserRepository;
import com.example.librarymanagementsystem.model.Book;
import com.example.librarymanagementsystem.model.BorrowingRecord;
import com.example.librarymanagementsystem.model.FinePayment;
import com.example.librarymanagementsystem.model.LibrarySettings;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.repository.FinePaymentRepository;
import com.example.librarymanagementsystem.service.LibrarySettingsService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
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
class FineReceiptWebControllerTest {
    @Autowired private MockMvc mockMvc;
    @MockBean private LibraryUserRepository libraryUserRepository;
    @MockBean private FinePaymentRepository paymentRepository;
    @MockBean private LibrarySettingsService librarySettingsService;

    @Test
    void rendersReceiptWithImmutablePaymentDetailsForAdministrator() throws Exception {
        FinePayment payment = payment();
        LibrarySettings settings = new LibrarySettings();
        settings.setCurrencyCode("KES");
        when(paymentRepository.findReceiptById(12L)).thenReturn(Optional.of(payment));
        when(librarySettingsService.getSettings()).thenReturn(settings);

        mockMvc.perform(get("/fines/payments/12/receipt").with(user("librarian").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("fines/receipt"))
                .andExpect(model().attribute("receiptNumber", "FINE-2026-00000012"))
                .andExpect(model().attribute("payment", payment))
                .andExpect(model().attribute("librarySettings", settings));

        verify(paymentRepository).findReceiptById(12L);
    }

    @Test
    void deniesReceiptAccessToNonAdministrators() throws Exception {
        mockMvc.perform(get("/fines/payments/12/receipt").with(user("staff").roles("EMPLOYEE")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(paymentRepository);
    }

    @Test
    void rejectsUnauthenticatedVisitors() throws Exception {
        mockMvc.perform(get("/fines/payments/12/receipt"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(paymentRepository);
    }

    private FinePayment payment() {
        Member member = new Member();
        member.setId(7L);
        member.setFirstName("Robin");
        member.setLastName("Mwaniki");
        member.setEmail("robin@example.org");
        member.setPhone("+254700000000");
        Book book = new Book();
        book.setId(8L);
        book.setTitle("Test Book");
        BorrowingRecord borrowing = new BorrowingRecord();
        borrowing.setId(9L);
        borrowing.setMember(member);
        borrowing.setBook(book);
        borrowing.setDueDate(LocalDateTime.of(2026, 12, 10, 10, 0));
        FinePayment payment = new FinePayment();
        payment.setId(12L);
        payment.setBorrowing(borrowing);
        payment.setAmount(new BigDecimal("250.00"));
        payment.setPaidAt(LocalDateTime.of(2026, 12, 18, 9, 30));
        payment.setRecordedBy("librarian");
        payment.setReference("MPESA-123");
        return payment;
    }
}
