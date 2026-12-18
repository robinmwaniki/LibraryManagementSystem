package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.model.BorrowingRecord;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.service.BorrowingService;
import com.example.librarymanagementsystem.service.FineLedgerService;
import com.example.librarymanagementsystem.service.LibrarySettingsService;
import com.example.librarymanagementsystem.service.MemberService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.ui.ExtendedModelMap;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MemberHistoryControllerTest {
    @Mock private BorrowingService borrowingService;
    @Mock private MemberService memberService;
    @Mock private FineLedgerService fineLedgerService;
    @Mock private LibrarySettingsService librarySettingsService;

    @Test
    void appliesStatusAndInclusiveDateFiltersWithSafePagination() {
        when(borrowingService.searchMemberHistory(eq(7L), eq(BorrowingRecord.BorrowStatus.RETURNED),
                any(), any(), any(Pageable.class))).thenReturn(Page.empty());
        when(memberService.getMemberById(7L)).thenReturn(new Member());
        when(fineLedgerService.outstandingForMember(7L)).thenReturn(java.math.BigDecimal.ZERO);
        when(librarySettingsService.getSettings()).thenReturn(new com.example.librarymanagementsystem.model.LibrarySettings());

        ExtendedModelMap model = new ExtendedModelMap();
        MemberHistoryController controller = new MemberHistoryController(
                borrowingService, memberService, fineLedgerService, librarySettingsService);
        assertEquals("members/history", controller.history(7L, "RETURNED",
                LocalDate.parse("2026-01-01"), LocalDate.parse("2026-01-31"), -2, 500, model));
        verify(borrowingService).searchMemberHistory(eq(7L), eq(BorrowingRecord.BorrowStatus.RETURNED),
                eq(LocalDate.parse("2026-01-01").atStartOfDay()),
                eq(LocalDate.parse("2026-02-01").atStartOfDay()), any(Pageable.class));
        assertEquals(100, model.getAttribute("pageSize"));
    }

    @Test
    void rejectsReversedDateRange() {
        assertThrows(org.springframework.web.server.ResponseStatusException.class, () ->
                new MemberHistoryController(borrowingService, memberService, fineLedgerService, librarySettingsService)
                        .history(7L, "", LocalDate.parse("2026-02-01"), LocalDate.parse("2026-01-01"),
                                0, 10, new ExtendedModelMap()));
        verifyNoInteractions(borrowingService);
    }
}
