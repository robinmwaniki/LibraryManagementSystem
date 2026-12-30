package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.DigitalLoan;
import com.example.librarymanagementsystem.model.DigitalTitle;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.model.LibraryUser;
import com.example.librarymanagementsystem.repository.DigitalLoanRepository;
import com.example.librarymanagementsystem.repository.DigitalTitleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DigitalLoanServiceTest {
    @Mock private DigitalLoanRepository loans;
    @Mock private DigitalTitleRepository titles;
    @Mock private LibraryUserService users;
    @Mock private AuditService audit;
    @InjectMocks private DigitalLoanService service;

    private Member member;
    private LibraryUser account;
    private DigitalTitle title;

    @BeforeEach
    void setUp() {
        member = new Member();
        member.setId(8L);
        account = new LibraryUser();
        account.setId(19L);
        account.setRole(LibraryUser.Role.MEMBER);
        account.setEnabled(true);
        account.setMember(member);
        title = new DigitalTitle();
        title.setId(12L);
        title.setActive(true);
        title.setFormat(DigitalTitle.Format.PDF);
        title.setRightsStatus(DigitalTitle.RightsStatus.LIBRARY_LICENSED);
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.APPROVED);
        title.setRightsEvidenceUrl("https://rights.example.org/licence/12");
        title.setLoanPeriodDays(14);
        title.setMaxConcurrentReaders(2);
        title.setStorageKey("digital-titles/12/licensed.pdf");
        title.setStoredContentType("application/pdf");
        title.setStoredContentLength(2048L);
        when(users.requireDigitalReaderAccountForUsername("reader")).thenReturn(account);
    }

    @Test
    void createsLoanUsingConfiguredPerTitlePeriod() {
        when(titles.findByIdForUpdate(12L)).thenReturn(Optional.of(title));
        when(titles.findByIdForUpdate(12L)).thenReturn(Optional.of(title));
        when(loans.countActiveForUserAndTitle(eq(12L), eq(19L), any())).thenReturn(0L);
        when(loans.countActiveForTitle(eq(12L), any())).thenReturn(1L);
        when(loans.save(any())).thenAnswer(call -> {
            DigitalLoan loan = call.getArgument(0);
            loan.setId(55L);
            return loan;
        });

        DigitalLoan loan = service.borrow("reader", 12L);

        assertEquals(55L, loan.getId());
        assertEquals(DigitalLoan.Status.ACTIVE, loan.getStatus());
        assertSame(member, loan.getMember());
        assertSame(account, loan.getLibraryUser());
        assertSame(title, loan.getDigitalTitle());
        assertEquals(loan.getBorrowedAt().plusDays(14), loan.getDueAt());
        verify(titles).findByIdForUpdate(12L);
        verify(audit).record(eq("DIGITAL_LOAN_CREATED"), eq("DIGITAL_LOAN"), eq(55L),
                isNull(), contains("titleId=12"));
    }

    @Test
    void enforcesConcurrentReaderLimitUnderTitleLock() {
        when(titles.findByIdForUpdate(12L)).thenReturn(Optional.of(title));
        when(titles.findByIdForUpdate(12L)).thenReturn(Optional.of(title));
        when(loans.countActiveForMemberAndTitle(eq(12L), eq(8L), any())).thenReturn(0L);
        when(loans.countActiveForTitle(eq(12L), any())).thenReturn(2L);

        assertThrows(IllegalStateException.class, () -> service.borrow("reader", 12L));

        verify(titles).findByIdForUpdate(12L);
        verify(loans, never()).save(any());
    }

    @Test
    void preventsDuplicateActiveLoanForSameMemberAndTitle() {
        when(titles.findByIdForUpdate(12L)).thenReturn(Optional.of(title));
        when(titles.findByIdForUpdate(12L)).thenReturn(Optional.of(title));
        when(loans.countActiveForMemberAndTitle(eq(12L), eq(8L), any())).thenReturn(1L);

        assertThrows(IllegalStateException.class, () -> service.borrow("reader", 12L));

        verify(loans, never()).countActiveForTitle(anyLong(), any());
        verify(loans, never()).save(any());
    }

    @Test
    void refusesLicensedTitlesWithoutConfiguredPolicyOrApprovedEvidence() {
        when(titles.findByIdForUpdate(12L)).thenReturn(Optional.of(title));
        when(titles.findByIdForUpdate(12L)).thenReturn(Optional.of(title));
        title.setLoanPeriodDays(null);
        assertThrows(IllegalStateException.class, () -> service.borrow("reader", 12L));
        title.setLoanPeriodDays(14);
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.PENDING);
        assertThrows(IllegalStateException.class, () -> service.borrow("reader", 12L));
        verify(loans, never()).save(any());
    }

    @Test
    void returnsOnlyTheBorrowingMembersActiveLoan() {
        DigitalLoan loan = new DigitalLoan();
        loan.setId(55L);
        loan.setMember(member);
        loan.setLibraryUser(account);
        loan.setDigitalTitle(title);
        loan.setStatus(DigitalLoan.Status.ACTIVE);
        loan.setBorrowedAt(LocalDateTime.now().minusDays(1));
        loan.setDueAt(LocalDateTime.now().plusDays(13));
        when(loans.findByIdForUpdate(55L)).thenReturn(Optional.of(loan));
        when(loans.save(loan)).thenReturn(loan);

        DigitalLoan returned = service.returnLoan("reader", 55L);

        assertEquals(DigitalLoan.Status.RETURNED, returned.getStatus());
        assertNotNull(returned.getReturnedAt());
        verify(audit).record(eq("DIGITAL_LOAN_RETURNED"), eq("DIGITAL_LOAN"), eq(55L),
                isNull(), contains("titleId=12"));
    }

    @Test
    void doesNotRevealAnotherMembersLoan() {
        Member other = new Member(); other.setId(99L);
        DigitalLoan loan = new DigitalLoan();
        loan.setId(55L); loan.setMember(other); loan.setDigitalTitle(title);
        loan.setStatus(DigitalLoan.Status.ACTIVE);
        when(loans.findByIdForUpdate(55L)).thenReturn(Optional.of(loan));

        assertThrows(IllegalArgumentException.class, () -> service.returnLoan("reader", 55L));
        verify(loans, never()).save(any());
    }

    @Test
    void requiresAnActiveMemberOwnedLoanBeforeRestrictedReaderActions() {
        when(loans.findActiveForUserAndTitle(eq(12L), eq(8L), any()))
                .thenReturn(Optional.empty());

        assertThrows(IllegalStateException.class, () -> service.requireActiveLoan("reader", 12L));

        verify(users).requireDigitalReaderAccountForUsername("reader");
        verify(loans).findActiveForMemberAndTitle(eq(12L), eq(8L), any());
    }

    @Test
    void acceptsAnActiveMemberOwnedLoanForRestrictedReaderActions() {
        DigitalLoan active = new DigitalLoan();
        active.setId(55L);
        active.setMember(member);
        active.setLibraryUser(account);
        active.setDigitalTitle(title);
        active.setStatus(DigitalLoan.Status.ACTIVE);
        active.setBorrowedAt(LocalDateTime.now().minusDays(1));
        active.setDueAt(LocalDateTime.now().plusDays(13));
        when(loans.findActiveForMemberAndTitle(eq(12L), eq(8L), any()))
                .thenReturn(Optional.of(active));

        assertDoesNotThrow(() -> service.requireActiveLoan("reader", 12L));

        verify(users).requireActiveMemberForUsername("reader");
        verify(loans).findActiveForMemberAndTitle(eq(12L), eq(8L), any());
    }

    @Test
    void allowsReborrowingAfterPreviousLoanExpires() {
        when(titles.findByIdForUpdate(12L)).thenReturn(Optional.of(title));
        when(loans.countActiveForMemberAndTitle(eq(12L), eq(8L), any())).thenReturn(0L);
        when(loans.countActiveForTitle(eq(12L), any())).thenReturn(0L);
        when(loans.save(any())).thenAnswer(call -> {
            DigitalLoan loan = call.getArgument(0);
            loan.setId(56L);
            return loan;
        });

        DigitalLoan renewed = service.borrow("reader", 12L);

        assertEquals(56L, renewed.getId());
        assertEquals(DigitalLoan.Status.ACTIVE, renewed.getStatus());
        verify(loans).countActiveForMemberAndTitle(eq(12L), eq(8L), any());
        verify(loans).countActiveForTitle(eq(12L), any());
        verify(loans).save(any(DigitalLoan.class));
    }

    @Test
    void treatsLoanWithNoUnexpiredActiveRecordAsUnavailableForReaderActions() {
        when(loans.findActiveForMemberAndTitle(eq(12L), eq(8L), any()))
                .thenReturn(Optional.empty());

        assertFalse(service.hasActiveLoan("reader", 12L));
        assertThrows(IllegalStateException.class, () -> service.requireActiveLoan("reader", 12L));

        verify(loans, times(2)).findActiveForMemberAndTitle(eq(12L), eq(8L), any());
    }

}
