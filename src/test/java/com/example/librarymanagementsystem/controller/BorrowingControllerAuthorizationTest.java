package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.model.BorrowingRecord;
import com.example.librarymanagementsystem.service.BorrowingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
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
    void anonymousMembersAndHrUsersCannotAccessBorrowingApi() throws Exception {
        List<MockHttpServletRequestBuilder> requests = List.of(
                get("/api/borrowings"),
                get("/api/borrowings/41"),
                get("/api/borrowings/member/17"),
                get("/api/borrowings/member/17/active"),
                get("/api/borrowings/overdue"),
                post("/api/borrowings/borrow").param("bookId", "8").param("memberId", "17"),
                post("/api/borrowings/41/renew"),
                post("/api/borrowings/return/41")
        );

        for (MockHttpServletRequestBuilder request : requests) {
            MockHttpServletRequestBuilder anonymous = request;
            if (request.getMethod().matches("POST")) {
                anonymous = request.with(csrf());
            }
            mockMvc.perform(anonymous).andExpect(status().isUnauthorized());

            MockHttpServletRequestBuilder member = request.with(user("member").roles("MEMBER"));
            MockHttpServletRequestBuilder hr = request.with(user("hr").roles("HR"));
            if (request.getMethod().matches("POST")) {
                member = member.with(csrf());
                hr = hr.with(csrf());
            }
            mockMvc.perform(member).andExpect(status().isForbidden());
            mockMvc.perform(hr).andExpect(status().isForbidden());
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
