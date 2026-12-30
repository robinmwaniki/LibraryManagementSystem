package com.example.librarymanagementsystem;

import com.example.librarymanagementsystem.model.DigitalTitle;
import com.example.librarymanagementsystem.model.DigitalLoan;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.model.LibraryUser;
import com.example.librarymanagementsystem.service.DigitalReadingProgressService;
import com.example.librarymanagementsystem.service.DigitalTitleService;
import com.example.librarymanagementsystem.service.DigitalLoanService;
import com.example.librarymanagementsystem.service.LibraryUserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.ArgumentCaptor.forClass;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DigitalLibraryWebControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private DigitalTitleService titles;

    @MockBean
    private DigitalReadingProgressService progress;

    @MockitoBean
    private DigitalLoanService loans;

    @MockBean
    private LibraryUserService users;

    @Test
    @WithMockUser(roles = "LIBRARIAN")
    void staffCannotOpenMemberDigitalLibrary() throws Exception {
        mockMvc.perform(get("/member/digital-library"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberCanOpenDigitalCatalogue() throws Exception {
        when(users.requireDigitalReaderAccountForUsername(anyString())).thenReturn(accountWithMember(new Member()));
        when(titles.search(anyString(), any())).thenReturn(Page.empty());

        mockMvc.perform(get("/member/digital-library"))
                .andExpect(status().isOk())
                .andExpect(view().name("member/digital-library"));
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void catalogueBoundsSearchLengthAndPageOffset() throws Exception {
        when(users.requireDigitalReaderAccountForUsername(anyString())).thenReturn(accountWithMember(new Member()));
        when(titles.search(anyString(), any(Pageable.class))).thenReturn(Page.empty());
        String oversizedSearch = "x".repeat(200);

        mockMvc.perform(get("/member/digital-library")
                        .param("search", oversizedSearch)
                        .param("page", "2147483647"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("search", "x".repeat(120)));

        var pageable = forClass(Pageable.class);
        verify(titles).search(eq("x".repeat(120)), pageable.capture());
        org.junit.jupiter.api.Assertions.assertEquals(10_000, pageable.getValue().getPageNumber());
        org.junit.jupiter.api.Assertions.assertEquals(12, pageable.getValue().getPageSize());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void catalogueTrimsSearchAndClampsNegativePage() throws Exception {
        when(users.requireDigitalReaderAccountForUsername(anyString())).thenReturn(accountWithMember(new Member()));
        when(titles.search(anyString(), any(Pageable.class))).thenReturn(Page.empty());

        mockMvc.perform(get("/member/digital-library")
                        .param("search", "  spring boot  ")
                        .param("page", "-8"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("search", "spring boot"));

        var pageable = forClass(Pageable.class);
        verify(titles).search(eq("spring boot"), pageable.capture());
        org.junit.jupiter.api.Assertions.assertEquals(0, pageable.getValue().getPageNumber());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberCanOpenReaderForVerifiedPublicDomainPdf() throws Exception {
        Member member = new Member();
        DigitalTitle title = new DigitalTitle();
        title.setId(12L);
        title.setTitle("Public-domain test title");
        title.setAuthor("Test Author");
        title.setFormat(DigitalTitle.Format.PDF);
        title.setRightsStatus(DigitalTitle.RightsStatus.PUBLIC_DOMAIN);
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.APPROVED);
        title.setRightsEvidenceUrl("https://example.org/rights");
        title.setStorageKey("digital-titles/12/test.pdf");
        title.setStoredContentType("application/pdf");
        title.setStoredContentLength(1024L);
        title.setActive(true);
        when(users.requireDigitalReaderAccountForUsername(anyString())).thenReturn(accountWithMember(member));
        when(titles.getActive(12L)).thenReturn(title);
        when(progress.getPage(anyString(), any(Long.class))).thenReturn(1);

        mockMvc.perform(get("/member/digital-library/12/reader").accept(MediaType.TEXT_HTML))
                .andExpect(status().isOk())
                .andExpect(view().name("member/digital-reader"))
                .andExpect(model().attribute("canRead", true));
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void readerRestoresTheSavedPdfPageInTheEmbeddedViewer() throws Exception {
        when(users.requireDigitalReaderAccountForUsername(anyString())).thenReturn(accountWithMember(new Member()));
        DigitalTitle title = new DigitalTitle();
        title.setId(23L);
        title.setTitle("Saved-page test title");
        title.setAuthor("Test Author");
        title.setFormat(DigitalTitle.Format.PDF);
        title.setRightsStatus(DigitalTitle.RightsStatus.PUBLIC_DOMAIN);
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.APPROVED);
        title.setRightsEvidenceUrl("https://example.org/rights");
        title.setStorageKey("digital-titles/23/test.pdf");
        title.setStoredContentType("application/pdf");
        title.setStoredContentLength(1024L);
        title.setActive(true);
        when(titles.getActive(23L)).thenReturn(title);
        when(progress.getPage(anyString(), eq(23L))).thenReturn(8);

        mockMvc.perform(get("/member/digital-library/23/reader").accept(MediaType.TEXT_HTML))
                .andExpect(status().isOk())
                .andExpect(model().attribute("savedPage", 8))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("#page=8")));
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void licensedTitleOffersBorrowInsteadOfUnrestrictedReading() throws Exception {
        when(users.requireDigitalReaderAccountForUsername(anyString())).thenReturn(accountWithMember(new Member()));
        DigitalTitle title = new DigitalTitle();
        title.setId(41L); title.setTitle("Licensed title"); title.setAuthor("Author");
        title.setFormat(DigitalTitle.Format.PDF);
        title.setRightsStatus(DigitalTitle.RightsStatus.LIBRARY_LICENSED);
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.APPROVED);
        title.setRightsEvidenceUrl("https://example.org/licence");
        title.setLoanPeriodDays(14); title.setMaxConcurrentReaders(2);
        title.setStorageKey("digital-titles/41/licensed.pdf");
        title.setStoredContentType("application/pdf"); title.setStoredContentLength(1024L);
        when(titles.getActive(41L)).thenReturn(title);
        when(loans.activeLoan(anyString(), eq(41L))).thenReturn(java.util.Optional.empty());

        mockMvc.perform(get("/member/digital-library/41/reader"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("canBorrow", true))
                .andExpect(model().attribute("canRead", false));
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void activeLicensedLoanEnablesReaderAndReturnControl() throws Exception {
        when(users.requireDigitalReaderAccountForUsername(anyString())).thenReturn(accountWithMember(new Member()));
        DigitalTitle title = new DigitalTitle();
        title.setId(42L); title.setTitle("Borrowed title"); title.setAuthor("Author");
        title.setFormat(DigitalTitle.Format.EPUB);
        title.setRightsStatus(DigitalTitle.RightsStatus.LIBRARY_LICENSED);
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.APPROVED);
        title.setRightsEvidenceUrl("https://example.org/licence");
        title.setLoanPeriodDays(14); title.setMaxConcurrentReaders(1);
        title.setStorageKey("digital-titles/42/licensed.epub");
        title.setStoredContentType("application/epub+zip"); title.setStoredContentLength(2048L);
        when(titles.getActive(42L)).thenReturn(title);
        DigitalLoan active = new DigitalLoan(); active.setId(77L);
        active.setDueAt(java.time.LocalDateTime.now().plusDays(14));
        when(loans.activeLoan(anyString(), eq(42L))).thenReturn(java.util.Optional.of(active));
        when(progress.getEpubLocation(anyString(), eq(42L))).thenReturn(null);

        mockMvc.perform(get("/member/digital-library/42/reader"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("canReadEpub", true))
                .andExpect(model().attribute("activeLoanId", 77L))
                .andExpect(model().attribute("canBorrow", false));
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void readerPageDoesNotEnablePdfWithoutStoredContent() throws Exception {
        when(users.requireDigitalReaderAccountForUsername(anyString())).thenReturn(accountWithMember(new Member()));
        DigitalTitle title = new DigitalTitle();
        title.setId(13L);
        title.setTitle("Not yet uploaded");
        title.setAuthor("Test Author");
        title.setFormat(DigitalTitle.Format.PDF);
        title.setRightsStatus(DigitalTitle.RightsStatus.PUBLIC_DOMAIN);
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.APPROVED);
        title.setRightsEvidenceUrl("https://example.org/rights");
        title.setActive(true);
        when(titles.getActive(13L)).thenReturn(title);

        mockMvc.perform(get("/member/digital-library/13/reader").accept(MediaType.TEXT_HTML))
                .andExpect(status().isOk())
                .andExpect(view().name("member/digital-reader"))
                .andExpect(model().attribute("canRead", false));

        verify(progress, never()).getPage(anyString(), any(Long.class));
    }

    @Test
    @WithMockUser(roles = "LIBRARIAN")
    void staffCannotOpenMemberDigitalReader() throws Exception {
        mockMvc.perform(get("/member/digital-library/14/reader"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberCanSeeEpubAvailabilityOnlyWhenRightsAndStoredContentAreVerified() throws Exception {
        when(users.requireDigitalReaderAccountForUsername(anyString())).thenReturn(accountWithMember(new Member()));
        DigitalTitle title = new DigitalTitle();
        title.setId(15L);
        title.setTitle("Open-access EPUB");
        title.setAuthor("Test Author");
        title.setFormat(DigitalTitle.Format.EPUB);
        title.setRightsStatus(DigitalTitle.RightsStatus.OPEN_ACCESS);
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.APPROVED);
        title.setRightsEvidenceUrl("https://example.org/rights");
        title.setStorageKey("digital-titles/15/test.epub");
        title.setStoredContentType("application/epub+zip");
        title.setStoredContentLength(2048L);
        title.setActive(true);
        when(titles.getActive(15L)).thenReturn(title);

        mockMvc.perform(get("/member/digital-library/15/reader").accept(MediaType.TEXT_HTML))
                .andExpect(status().isOk())
                .andExpect(view().name("member/digital-reader"))
                .andExpect(model().attribute("canRead", false))
                .andExpect(model().attribute("epubAvailable", true))
                .andExpect(model().attribute("canReadEpub", true));

        verify(progress, never()).getPage(anyString(), any(Long.class));
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void readerDoesNotExposeEpubWhenRightsEvidenceIsMissingOrContentTypeIsWrong() throws Exception {
        when(users.requireDigitalReaderAccountForUsername(anyString())).thenReturn(accountWithMember(new Member()));
        DigitalTitle title = new DigitalTitle();
        title.setId(16L);
        title.setTitle("Unverified EPUB");
        title.setAuthor("Test Author");
        title.setFormat(DigitalTitle.Format.EPUB);
        title.setRightsStatus(DigitalTitle.RightsStatus.OPEN_ACCESS);
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.APPROVED);
        title.setStorageKey("digital-titles/16/test.epub");
        title.setStoredContentType("application/octet-stream");
        title.setStoredContentLength(2048L);
        title.setActive(true);
        when(titles.getActive(16L)).thenReturn(title);

        mockMvc.perform(get("/member/digital-library/16/reader").accept(MediaType.TEXT_HTML))
                .andExpect(status().isOk())
                .andExpect(model().attribute("epubAvailable", false))
                .andExpect(model().attribute("canRead", false));
    }

    @ParameterizedTest
    @EnumSource(value = DigitalTitle.RightsStatus.class, names = {
            "LIBRARY_LICENSED", "LIBRARY_OWNED", "LINK_ONLY"
    })
    @WithMockUser(roles = "MEMBER")
    void readerNeverEnablesFullTextForRightsThatNeedAdditionalEntitlements(
            DigitalTitle.RightsStatus rightsStatus) throws Exception {
        when(users.requireDigitalReaderAccountForUsername(anyString())).thenReturn(accountWithMember(new Member()));
        DigitalTitle title = new DigitalTitle();
        title.setId(21L);
        title.setTitle("Restricted title");
        title.setAuthor("Test Author");
        title.setFormat(DigitalTitle.Format.PDF);
        title.setRightsStatus(rightsStatus);
        title.setRightsEvidenceUrl("https://example.org/licence");
        title.setStorageKey("digital-titles/21/restricted.pdf");
        title.setStoredContentType("application/pdf");
        title.setStoredContentLength(1024L);
        title.setActive(true);
        when(titles.getActive(21L)).thenReturn(title);

        mockMvc.perform(get("/member/digital-library/21/reader").accept(MediaType.TEXT_HTML))
                .andExpect(status().isOk())
                .andExpect(view().name("member/digital-reader"))
                .andExpect(model().attribute("canRead", false))
                .andExpect(model().attribute("epubAvailable", false));

        verify(progress, never()).getPage(anyString(), any(Long.class));
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void rejectedRightsNeverEnableMemberReaderEvenWhenAStoredFileExists() throws Exception {
        when(users.requireDigitalReaderAccountForUsername(anyString())).thenReturn(accountWithMember(new Member()));
        DigitalTitle title = new DigitalTitle();
        title.setId(24L);
        title.setTitle("Rights-rejected title");
        title.setAuthor("Test Author");
        title.setFormat(DigitalTitle.Format.PDF);
        title.setRightsStatus(DigitalTitle.RightsStatus.PUBLIC_DOMAIN);
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.REJECTED);
        title.setRightsEvidenceUrl("https://example.org/rights");
        title.setStorageKey("digital-titles/24/rejected.pdf");
        title.setStoredContentType("application/pdf");
        title.setStoredContentLength(1024L);
        title.setActive(true);
        when(titles.getActive(24L)).thenReturn(title);

        mockMvc.perform(get("/member/digital-library/24/reader").accept(MediaType.TEXT_HTML))
                .andExpect(status().isOk())
                .andExpect(view().name("member/digital-reader"))
                .andExpect(model().attribute("canRead", false))
                .andExpect(model().attribute("canReadEpub", false));

        verify(loans, never()).activeLoan(anyString(), eq(24L));
        verify(progress, never()).getPage(anyString(), eq(24L));
        verify(progress, never()).getEpubLocation(anyString(), eq(24L));
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void readerRequiresRightsEvidenceEvenForOpenAccessPdf() throws Exception {
        when(users.requireDigitalReaderAccountForUsername(anyString())).thenReturn(accountWithMember(new Member()));
        DigitalTitle title = new DigitalTitle();
        title.setId(22L);
        title.setTitle("Open access without evidence");
        title.setAuthor("Test Author");
        title.setFormat(DigitalTitle.Format.PDF);
        title.setRightsStatus(DigitalTitle.RightsStatus.OPEN_ACCESS);
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.APPROVED);
        title.setRightsEvidenceUrl(" ");
        title.setStorageKey("digital-titles/22/unverified.pdf");
        title.setStoredContentType("application/pdf");
        title.setStoredContentLength(1024L);
        title.setActive(true);
        when(titles.getActive(22L)).thenReturn(title);

        mockMvc.perform(get("/member/digital-library/22/reader").accept(MediaType.TEXT_HTML))
                .andExpect(status().isOk())
                .andExpect(model().attribute("canRead", false));

        verify(progress, never()).getPage(anyString(), any(Long.class));
    }

    @Test
    @WithMockUser(roles = "DIGITAL_READER")
    void digitalOnlyReaderCanOpenCatalogueWithoutPhysicalMember() throws Exception {
        when(users.requireDigitalReaderAccountForUsername(anyString())).thenReturn(digitalOnlyAccount());
        when(titles.search(anyString(), any(Pageable.class))).thenReturn(Page.empty());

        mockMvc.perform(get("/reader/digital-library"))
                .andExpect(status().isOk())
                .andExpect(view().name("member/digital-library"))
                .andExpect(model().attribute("digitalReaderOnly", true))
                .andExpect(model().attribute("catalogueUrl", "/reader/digital-library"));
    }

    @Test
    @WithMockUser(roles = "DIGITAL_READER")
    void digitalReaderCatalogueLinksTitlesToReaderNamespace() throws Exception {
        when(users.requireDigitalReaderAccountForUsername(anyString())).thenReturn(digitalOnlyAccount());
        DigitalTitle title = new DigitalTitle();
        title.setId(56L);
        title.setTitle("Licensed catalogue item");
        title.setAuthor("Test Author");
        title.setFormat(DigitalTitle.Format.PDF);
        title.setRightsStatus(DigitalTitle.RightsStatus.LIBRARY_LICENSED);
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.APPROVED);
        title.setRightsEvidenceUrl("https://example.org/licence/56");
        when(titles.search(anyString(), any(Pageable.class))).thenReturn(
                new org.springframework.data.domain.PageImpl<>(
                        java.util.List.of(title), org.springframework.data.domain.PageRequest.of(0, 12), 1));

        mockMvc.perform(get("/reader/digital-library"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "/reader/digital-library/56/reader")));
    }

    @Test
    @WithMockUser(roles = "DIGITAL_READER")
    void digitalOnlyReaderCanOpenPublicPdfAndRestoreAccountOwnedProgress() throws Exception {
        when(users.requireDigitalReaderAccountForUsername(anyString())).thenReturn(digitalOnlyAccount());
        DigitalTitle title = new DigitalTitle();
        title.setId(31L);
        title.setTitle("Digital-only open PDF");
        title.setAuthor("Test Author");
        title.setFormat(DigitalTitle.Format.PDF);
        title.setRightsStatus(DigitalTitle.RightsStatus.PUBLIC_DOMAIN);
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.APPROVED);
        title.setRightsEvidenceUrl("https://example.org/digital-reader-rights");
        title.setStorageKey("digital-titles/31/open.pdf");
        title.setStoredContentType("application/pdf");
        title.setStoredContentLength(1024L);
        title.setActive(true);
        when(titles.getActive(31L)).thenReturn(title);
        when(progress.getPage(anyString(), eq(31L))).thenReturn(6);

        mockMvc.perform(get("/reader/digital-library/31/reader"))
                .andExpect(status().isOk())
                .andExpect(view().name("member/digital-reader"))
                .andExpect(model().attribute("digitalReaderOnly", true))
                .andExpect(model().attribute("canRead", true))
                .andExpect(model().attribute("savedPage", 6))
                .andExpect(model().attribute("catalogueUrl", "/reader/digital-library"));

        verify(progress).getPage(anyString(), eq(31L));
    }

    @Test
    @WithMockUser(roles = "DIGITAL_READER")
    void digitalOnlyReaderCanBorrowLicensedTitleFromBrowserReader() throws Exception {
        when(users.requireDigitalReaderAccountForUsername(anyString())).thenReturn(digitalOnlyAccount());
        DigitalTitle title = new DigitalTitle();
        title.setId(32L);
        title.setTitle("Digital-only licensed title");
        title.setAuthor("Test Author");
        title.setFormat(DigitalTitle.Format.EPUB);
        title.setRightsStatus(DigitalTitle.RightsStatus.LIBRARY_LICENSED);
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.APPROVED);
        title.setRightsEvidenceUrl("https://example.org/licence/32");
        title.setLoanPeriodDays(14);
        title.setMaxConcurrentReaders(1);
        title.setStorageKey("digital-titles/32/licensed.epub");
        title.setStoredContentType("application/epub+zip");
        title.setStoredContentLength(2048L);
        title.setActive(true);
        when(titles.getActive(32L)).thenReturn(title);
        when(loans.activeLoan(anyString(), eq(32L))).thenReturn(java.util.Optional.empty());

        mockMvc.perform(get("/reader/digital-library/32/reader"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("digitalReaderOnly", true))
                .andExpect(model().attribute("canBorrow", true))
                .andExpect(model().attribute("canReadEpub", false));
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void physicalMemberCannotUseDigitalReaderOnlyRoute() throws Exception {
        mockMvc.perform(get("/reader/digital-library"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "DIGITAL_READER")
    void digitalReaderCannotOpenPhysicalMemberRoute() throws Exception {
        mockMvc.perform(get("/member/digital-library"))
                .andExpect(status().isForbidden());
    }

    private LibraryUser accountWithMember(Member member) {
        LibraryUser account = new LibraryUser();
        account.setId(71L);
        account.setRole(LibraryUser.Role.MEMBER);
        account.setEnabled(true);
        account.setMember(member);
        return account;
    }

    private LibraryUser digitalOnlyAccount() {
        LibraryUser account = new LibraryUser();
        account.setId(92L);
        account.setUsername("digital-reader");
        account.setRole(LibraryUser.Role.MEMBER);
        account.setEnabled(true);
        account.setEmail("digital-reader@example.test");
        account.setEmailVerified(true);
        return account;
    }

    @Test
    void anonymousVisitorCannotOpenMemberDigitalLibrary() throws Exception {
        mockMvc.perform(get("/member/digital-library"))
                .andExpect(status().isUnauthorized());
    }
}
