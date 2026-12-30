package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.model.DigitalTitle;
import com.example.librarymanagementsystem.model.DigitalLoan;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.model.LibraryUser;
import com.example.librarymanagementsystem.service.DigitalReadingProgressService;
import com.example.librarymanagementsystem.service.DigitalTitleService;
import com.example.librarymanagementsystem.service.DigitalLoanService;
import com.example.librarymanagementsystem.service.LibraryUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Controller
@PreAuthorize("hasAnyRole('MEMBER', 'DIGITAL_READER')")
@RequiredArgsConstructor
public class DigitalLibraryWebController {
    private static final int MAX_SEARCH_LENGTH = 120;
    private static final int MAX_CATALOGUE_PAGE = 10_000;
    private static final int PAGE_SIZE = 12;

    private final DigitalTitleService titles;
    private final DigitalReadingProgressService progress;
    private final DigitalLoanService loans;
    private final LibraryUserService users;

    @GetMapping({"/member/digital-library", "/reader/digital-library"})
    public String catalogue(@RequestParam(defaultValue = "") String search,
                            @RequestParam(defaultValue = "0") int page,
                            Authentication authentication,
                            Model model) {
        LibraryUser account = users.requireDigitalReaderAccountForUsername(authentication.getName());
        Member member = account.getMember();
        String normalizedSearch = search == null ? "" : search.trim();
        if (normalizedSearch.length() > MAX_SEARCH_LENGTH) {
            normalizedSearch = normalizedSearch.substring(0, MAX_SEARCH_LENGTH);
        }
        int boundedPage = Math.max(0, Math.min(page, MAX_CATALOGUE_PAGE));
        boolean digitalReaderOnly = member == null;
        model.addAttribute("member", member);
        model.addAttribute("digitalReaderOnly", digitalReaderOnly);
        model.addAttribute("catalogueUrl", digitalReaderOnly ? "/reader/digital-library" : "/member/digital-library");
        model.addAttribute("readerBasePath", digitalReaderOnly ? "/reader/digital-library" : "/member/digital-library");
        model.addAttribute("search", normalizedSearch);
        var titlePage = titles.search(normalizedSearch,
                PageRequest.of(boundedPage, PAGE_SIZE, Sort.by(Sort.Direction.ASC, "title")));
        model.addAttribute("titles", titlePage);
        String encodedSearch = URLEncoder.encode(normalizedSearch, StandardCharsets.UTF_8);
        if (titlePage.hasPrevious()) {
            model.addAttribute("previousPageUrl", (digitalReaderOnly ? "/reader/digital-library" : "/member/digital-library")
                    + "?search=" + encodedSearch + "&page=" + (titlePage.getNumber() - 1));
        }
        if (titlePage.hasNext()) {
            model.addAttribute("nextPageUrl", (digitalReaderOnly ? "/reader/digital-library" : "/member/digital-library")
                    + "?search=" + encodedSearch + "&page=" + (titlePage.getNumber() + 1));
        }
        return "member/digital-library";
    }

    @GetMapping({"/member/digital-library/{id}/reader", "/reader/digital-library/{id}/reader"})
    public String reader(@PathVariable Long id, Authentication authentication, Model model) {
        LibraryUser account = users.requireDigitalReaderAccountForUsername(authentication.getName());
        Member member = account.getMember();
        DigitalTitle title = titles.getActive(id);
        boolean rightsAllowReading = title.getRightsReviewStatus() == DigitalTitle.RightsReviewStatus.APPROVED
                && title.getRightsEvidenceUrl() != null
                && !title.getRightsEvidenceUrl().isBlank()
                && (title.getRightsStatus() == DigitalTitle.RightsStatus.PUBLIC_DOMAIN
                    || title.getRightsStatus() == DigitalTitle.RightsStatus.OPEN_ACCESS);
        boolean storedContentAvailable = title.getStorageKey() != null && !title.getStorageKey().isBlank()
                && title.getStoredContentType() != null && title.getStoredContentLength() != null
                && title.getStoredContentLength() > 0;
        boolean loanControlled = title.getRightsStatus() == DigitalTitle.RightsStatus.LIBRARY_LICENSED
                || title.getRightsStatus() == DigitalTitle.RightsStatus.LIBRARY_OWNED;
        boolean loanPolicyConfigured = title.getLoanPeriodDays() != null && title.getLoanPeriodDays() > 0
                && title.getMaxConcurrentReaders() != null && title.getMaxConcurrentReaders() > 0;
        java.util.Optional<DigitalLoan> activeLoan = loanControlled && loanPolicyConfigured
                && storedContentAvailable && title.getRightsReviewStatus() == DigitalTitle.RightsReviewStatus.APPROVED
                ? loans.activeLoan(authentication.getName(), id) : java.util.Optional.empty();
        boolean loanAccess = activeLoan.isPresent();
        boolean canBorrow = loanControlled && loanPolicyConfigured && storedContentAvailable
                && title.getRightsReviewStatus() == DigitalTitle.RightsReviewStatus.APPROVED
                && title.getRightsEvidenceUrl() != null && !title.getRightsEvidenceUrl().isBlank()
                && !loanAccess && ((title.getFormat() == DigitalTitle.Format.PDF
                    && "application/pdf".equals(title.getStoredContentType()))
                    || (title.getFormat() == DigitalTitle.Format.EPUB
                    && "application/epub+zip".equals(title.getStoredContentType())));
        boolean pdfAvailable = (rightsAllowReading || loanAccess) && storedContentAvailable
                && title.getFormat() == DigitalTitle.Format.PDF
                && "application/pdf".equals(title.getStoredContentType());
        boolean epubAvailable = (rightsAllowReading || loanAccess) && storedContentAvailable
                && title.getFormat() == DigitalTitle.Format.EPUB
                && "application/epub+zip".equals(title.getStoredContentType());
        boolean digitalReaderOnly = member == null;
        model.addAttribute("member", member);
        model.addAttribute("digitalReaderOnly", digitalReaderOnly);
        model.addAttribute("catalogueUrl", digitalReaderOnly ? "/reader/digital-library" : "/member/digital-library");
        model.addAttribute("title", title);
        model.addAttribute("canRead", pdfAvailable);
        model.addAttribute("canBorrow", canBorrow);
        model.addAttribute("loanControlled", loanControlled);
        model.addAttribute("loanPolicyConfigured", loanPolicyConfigured);
        model.addAttribute("activeLoanId", activeLoan.map(DigitalLoan::getId).orElse(null));
        model.addAttribute("activeLoanDueAt", activeLoan.map(DigitalLoan::getDueAt).orElse(null));
        model.addAttribute("epubAvailable", epubAvailable);
        model.addAttribute("canReadEpub", epubAvailable);
        model.addAttribute("savedCfi", epubAvailable ? progress.getEpubLocation(authentication.getName(), id) : null);
        model.addAttribute("savedPage", pdfAvailable ? progress.getPage(authentication.getName(), id) : 1);
        return "member/digital-reader";
    }
}
