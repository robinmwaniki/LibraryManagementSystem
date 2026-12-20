package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.model.Book;
import com.example.librarymanagementsystem.model.LibrarySettings;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.service.BookService;
import com.example.librarymanagementsystem.service.BorrowingService;
import com.example.librarymanagementsystem.service.LibrarySettingsService;
import com.example.librarymanagementsystem.service.MemberService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.ui.Model;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BorrowingWebControllerTest {

    @Mock
    private BorrowingService borrowingService;

    @Mock
    private BookService bookService;

    @Mock
    private MemberService memberService;

    @Mock
    private LibrarySettingsService librarySettingsService;

    @Test
    void borrowFormProvidesCurrentSettingsAndOnlyActiveMembers() {
        BorrowingWebController controller = new BorrowingWebController(
                borrowingService, bookService, memberService, librarySettingsService);
        LibrarySettings settings = new LibrarySettings();
        settings.setLoanPeriodDays(21);
        settings.setFinePerDay(2.5);
        settings.setMaxFine(100.0);

        Member active = new Member();
        active.setStatus(Member.MembershipStatus.ACTIVE);
        active.setMaxBooksAllowed(3);
        Member suspended = new Member();
        suspended.setStatus(Member.MembershipStatus.SUSPENDED);

        when(bookService.getAvailableBooks()).thenReturn(List.of());
        when(memberService.getAllMembers()).thenReturn(List.of(active, suspended));
        when(librarySettingsService.getSettings()).thenReturn(settings);
        Model model = new ExtendedModelMap();

        assertEquals("borrowings/borrow", controller.showBorrowForm(model));
        assertSame(settings, model.getAttribute("settings"));
        assertEquals(List.of(active), model.getAttribute("activeMembers"));
        assertEquals(List.of(), model.getAttribute("availableBooks"));
        verify(librarySettingsService).getSettings();
    }

    @Test
    void failedBorrowRepopulatesSettingsAndPreservesSelectedIds() {
        BorrowingWebController controller = new BorrowingWebController(
                borrowingService, bookService, memberService, librarySettingsService);
        LibrarySettings settings = new LibrarySettings();
        settings.setLoanPeriodDays(10);
        Member active = new Member();
        active.setStatus(Member.MembershipStatus.ACTIVE);

        when(borrowingService.borrowBook(7L, 9L)).thenThrow(new IllegalStateException("Limit reached"));
        when(bookService.getAvailableBooks()).thenReturn(List.of());
        when(memberService.getAllMembers()).thenReturn(List.of(active));
        when(librarySettingsService.getSettings()).thenReturn(settings);
        Model model = new ExtendedModelMap();

        assertEquals("borrowings/borrow", controller.borrowBook(7L, 9L, model));
        assertEquals("Limit reached", model.getAttribute("error"));
        assertEquals(7L, model.getAttribute("bookId"));
        assertEquals(9L, model.getAttribute("memberId"));
        assertSame(settings, model.getAttribute("settings"));
    }
}
