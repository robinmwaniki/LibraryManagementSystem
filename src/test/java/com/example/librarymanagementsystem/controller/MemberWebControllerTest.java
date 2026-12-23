package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.service.BorrowingService;
import com.example.librarymanagementsystem.service.FineLedgerService;
import com.example.librarymanagementsystem.service.LibrarySettingsService;
import com.example.librarymanagementsystem.service.MemberService;
import com.example.librarymanagementsystem.model.Member;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.ui.ExtendedModelMap;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MemberWebControllerTest {

    @Test
    void memberListClampsNegativePageAndOversizedPageSize() {
        MemberService members = mock(MemberService.class);
        FineLedgerService fines = mock(FineLedgerService.class);
        LibrarySettingsService settings = mock(LibrarySettingsService.class);
        when(members.searchMembers(eq("alice"), isNull(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        MemberWebController controller = new MemberWebController(
                members, mock(BorrowingService.class), fines, settings);
        ExtendedModelMap model = new ExtendedModelMap();

        assertEquals("members/list", controller.listMembers("alice", "", -4, 500, model));

        var pageable = org.mockito.ArgumentCaptor.forClass(Pageable.class);
        verify(members).searchMembers(eq("alice"), isNull(), pageable.capture());
        assertEquals(0, pageable.getValue().getPageNumber());
        assertEquals(100, pageable.getValue().getPageSize());
        assertEquals(100, model.getAttribute("pageSize"));
        assertEquals("alice", model.getAttribute("search"));
        verify(settings).getSettings();
        verifyNoInteractions(fines);
    }

    @Test
    void memberListClampsPageSizeToMinimumAndIgnoresInvalidStatus() {
        MemberService members = mock(MemberService.class);
        when(members.searchMembers(nullable(String.class), nullable(Member.MembershipStatus.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        MemberWebController controller = new MemberWebController(
                members, mock(BorrowingService.class), mock(FineLedgerService.class),
                mock(LibrarySettingsService.class));
        ExtendedModelMap model = new ExtendedModelMap();

        assertEquals("members/list", controller.listMembers(" ", "not-a-status", 2, 1, model));

        var pageable = org.mockito.ArgumentCaptor.forClass(Pageable.class);
        verify(members).searchMembers(isNull(), isNull(), pageable.capture());
        assertEquals(2, pageable.getValue().getPageNumber());
        assertEquals(5, pageable.getValue().getPageSize());
        assertEquals("", model.getAttribute("selectedStatus"));
        assertEquals(5, model.getAttribute("pageSize"));
    }
}
