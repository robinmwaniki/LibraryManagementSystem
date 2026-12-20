package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.model.BorrowingRecord;
import com.example.librarymanagementsystem.service.BookService;
import com.example.librarymanagementsystem.service.BorrowingService;
import com.example.librarymanagementsystem.service.MemberService;
import com.example.librarymanagementsystem.service.LibrarySettingsService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.ui.ExtendedModelMap;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BorrowingListControllerTest {
    @Mock private BorrowingService borrowingService;
    @Mock private BookService bookService;
    @Mock private MemberService memberService;
    @Mock private LibrarySettingsService librarySettingsService;

    @Test
    void listClampsPageSizeAndUsesAllowListedSortField() {
        BorrowingWebController controller = new BorrowingWebController(borrowingService, bookService, memberService, librarySettingsService);
        when(borrowingService.searchBorrowings(isNull(), eq(false), isNull(), isNull(), isNull(), any(Pageable.class)))
                .thenReturn(Page.empty());
        when(borrowingService.countOverdueBorrowings()).thenReturn(0L);

        assertEquals("borrowings/list", controller.listBorrowings(
                -2, 500, null, false, null, null, null, "id;delete", "asc", new ExtendedModelMap()));

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(borrowingService).searchBorrowings(isNull(), eq(false), isNull(), isNull(), isNull(), pageable.capture());
        assertEquals(0, pageable.getValue().getPageNumber());
        assertEquals(100, pageable.getValue().getPageSize());
        assertEquals("borrowDate", pageable.getValue().getSort().iterator().next().getProperty());
    }

    @Test
    void listPassesStatusMemberAndInclusiveDateRangeAsExclusiveUpperBound() {
        BorrowingWebController controller = new BorrowingWebController(borrowingService, bookService, memberService, librarySettingsService);
        when(borrowingService.searchBorrowings(any(), eq(true), eq(42L), any(), any(), any(Pageable.class)))
                .thenReturn(Page.empty());
        when(borrowingService.countOverdueBorrowings()).thenReturn(2L);
        ExtendedModelMap model = new ExtendedModelMap();

        controller.listBorrowings(1, 25, BorrowingRecord.BorrowStatus.BORROWED, true, 42L,
                LocalDate.of(2026, 1, 2), LocalDate.of(2026, 1, 31), "dueDate", "asc", model);

        ArgumentCaptor<LocalDateTime> from = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<LocalDateTime> to = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(borrowingService).searchBorrowings(eq(BorrowingRecord.BorrowStatus.BORROWED), eq(true), eq(42L),
                from.capture(), to.capture(), pageable.capture());
        assertEquals(LocalDate.of(2026, 1, 2).atStartOfDay(), from.getValue());
        assertEquals(LocalDate.of(2026, 2, 1).atStartOfDay(), to.getValue());
        assertEquals("dueDate", pageable.getValue().getSort().iterator().next().getProperty());
        assertEquals("2", model.getAttribute("overdueCount").toString());
    }
}
