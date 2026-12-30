package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.model.BorrowingRecord;
import com.example.librarymanagementsystem.service.BorrowingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(BorrowingController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class BorrowingControllerAuthorizationTest {
    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private BorrowingService borrowingService;

    @Test
    void administratorsAndLibrariansCanInvokeEveryBorrowingEndpoint() throws Exception {
        BorrowingRecord record = new BorrowingRecord();
        when(borrowingService.borrowBook(8L, 17L)).thenReturn(record);
        when(borrowingService.renewBook(41L)).thenReturn(record);
        when(borrowingService.returnBook(41L)).thenReturn(record);
        when(borrowingService.getMemberBorrowingHistory(17L)).thenReturn(List.of());
        when(borrowingService.getActiveBorrowingsByMember(17L)).thenReturn(List.of());
        when(borrowingService.getOverdueBorrowings()).thenReturn(List.of());
        when(borrowingService.getAllBorrowings()).thenReturn(List.of());
        when(borrowingService.getBorrowingById(41L)).thenReturn(record);

        for (String[] identity : List.of(new String[]{"admin", "ADMIN"}, new String[]{"librarian", "LIBRARIAN"})) {
            var principal = user(identity[0]).roles(identity[1]);
            mockMvc.perform(post("/api/borrowings/borrow").param("bookId", "8").param("memberId", "17")
                            .with(principal).with(csrf()))
                    .andExpect(status().isCreated());
            mockMvc.perform(post("/api/borrowings/41/renew").with(principal).with(csrf()))
                    .andExpect(status().isOk());
            mockMvc.perform(post("/api/borrowings/return/41").with(principal).with(csrf()))
                    .andExpect(status().isOk());
            mockMvc.perform(get("/api/borrowings/member/17").with(principal))
                    .andExpect(status().isOk()).andExpect(content().json("[]"));
            mockMvc.perform(get("/api/borrowings/member/17/active").with(principal))
                    .andExpect(status().isOk()).andExpect(content().json("[]"));
            mockMvc.perform(get("/api/borrowings/overdue").with(principal))
                    .andExpect(status().isOk()).andExpect(content().json("[]"));
            mockMvc.perform(get("/api/borrowings").with(principal))
                    .andExpect(status().isOk()).andExpect(content().json("[]"));
            mockMvc.perform(get("/api/borrowings/41").with(principal))
                    .andExpect(status().isOk());
        }

        verify(borrowingService, times(2)).borrowBook(8L, 17L);
        verify(borrowingService, times(2)).renewBook(41L);
        verify(borrowingService, times(2)).returnBook(41L);
        verify(borrowingService, times(2)).getMemberBorrowingHistory(17L);
        verify(borrowingService, times(2)).getActiveBorrowingsByMember(17L);
        verify(borrowingService, times(2)).getOverdueBorrowings();
        verify(borrowingService, times(2)).getAllBorrowings();
        verify(borrowingService, times(2)).getBorrowingById(41L);
        verifyNoMoreInteractions(borrowingService);
    }

    @Test
    void anonymousMembersAndHrUsersCannotAccessBorrowingApi() throws Exception {
        List<String> readPaths = List.of(
                "/api/borrowings",
                "/api/borrowings/41",
                "/api/borrowings/member/17",
                "/api/borrowings/member/17/active",
                "/api/borrowings/overdue"
        );

        for (String path : readPaths) {
            mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
            mockMvc.perform(get(path).with(user("member").roles("MEMBER")))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get(path).with(user("hr").roles("HR")))
                    .andExpect(status().isForbidden());
        }

        List<MockHttpServletRequestBuilder> writeRequests = List.of(
                post("/api/borrowings/borrow").param("bookId", "8").param("memberId", "17"),
                post("/api/borrowings/41/renew"),
                post("/api/borrowings/return/41")
        );
        for (MockHttpServletRequestBuilder request : writeRequests) {
            mockMvc.perform(request.with(csrf())).andExpect(status().isUnauthorized());
            mockMvc.perform(request.with(user("member").roles("MEMBER")).with(csrf()))
                    .andExpect(status().isForbidden());
            mockMvc.perform(request.with(user("hr").roles("HR")).with(csrf()))
                    .andExpect(status().isForbidden());
        }

        verifyNoInteractions(borrowingService);
    }

    @Test
    void administratorsAndLibrariansCanReadBorrowingRecords() throws Exception {
        when(borrowingService.getAllBorrowings()).thenReturn(List.of(new BorrowingRecord()));

        mockMvc.perform(get("/api/borrowings").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(get("/api/borrowings").with(user("librarian").roles("LIBRARIAN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(1));

        verify(borrowingService, times(2)).getAllBorrowings();
        verifyNoMoreInteractions(borrowingService);
    }
}
