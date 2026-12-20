package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.dto.BookDTO;
import com.example.librarymanagementsystem.model.Book;
import com.example.librarymanagementsystem.service.BookService;
import com.example.librarymanagementsystem.service.BookImportPreview;
import com.example.librarymanagementsystem.service.BookImportService;
import com.example.librarymanagementsystem.service.BookImportSummary;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.web.multipart.MultipartFile;
import jakarta.servlet.http.HttpSession;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Map;

@Controller
@RequestMapping("/books")
@RequiredArgsConstructor
public class BookWebController {
    private static final Map<String, String> SORT_FIELDS = Map.of(
            "title", "title",
            "author", "author",
            "publicationDate", "publicationYear",
            "recentlyAdded", "createdAt"
    );

    private final BookService bookService;
    private final BookImportService bookImportService;
    private static final String IMPORT_PREVIEW_SESSION_KEY = "libraryBookImportPreview";

    @GetMapping
    public String listBooks(@RequestParam(defaultValue = "") String search,
                            @RequestParam(defaultValue = "") String category,
                            @RequestParam(defaultValue = "false") boolean availableOnly,
                            @RequestParam(defaultValue = "recentlyAdded") String sort,
                            @RequestParam(defaultValue = "asc") String direction,
                            @RequestParam(defaultValue = "0") int page,
                            @RequestParam(defaultValue = "10") int size,
                            Model model) {
        String sortField = SORT_FIELDS.getOrDefault(sort, "createdAt");
        Sort.Direction sortDirection = "desc".equalsIgnoreCase(direction)
                ? Sort.Direction.DESC : Sort.Direction.ASC;
        if ("recentlyAdded".equals(sort)) {
            sortDirection = Sort.Direction.DESC;
        }

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 5), 100);
        Page<Book> books = bookService.searchBooks(search, category, availableOnly,
                PageRequest.of(safePage, safeSize, Sort.by(sortDirection, sortField)));
        model.addAttribute("books", books);
        model.addAttribute("categories", bookService.getCategories());
        model.addAttribute("search", search);
        model.addAttribute("selectedCategory", category);
        model.addAttribute("availableOnly", availableOnly);
        model.addAttribute("sort", sort);
        model.addAttribute("direction", sortDirection.name().toLowerCase());
        model.addAttribute("pageSize", safeSize);
        return "books/list";
    }


    @GetMapping("/import")
    public String showImportPage() {
        return "books/import";
    }

    @PostMapping("/import/preview")
    public String previewImport(@RequestParam("file") MultipartFile file,
                                HttpSession session, Model model) {
        session.removeAttribute(IMPORT_PREVIEW_SESSION_KEY);
        try {
            BookImportPreview preview = bookImportService.preview(file);
            session.setAttribute(IMPORT_PREVIEW_SESSION_KEY, preview);
            model.addAttribute("preview", preview);
            model.addAttribute("fileName", file.getOriginalFilename());
        } catch (IllegalArgumentException ex) {
            model.addAttribute("error", ex.getMessage());
        }
        return "books/import";
    }

    @PostMapping("/import/commit")
    public String commitImport(@RequestParam String token,
                              @RequestParam(defaultValue = "false") boolean skipDuplicates,
                              HttpSession session, Model model,
                              RedirectAttributes redirectAttributes) {
        Object stored = session.getAttribute(IMPORT_PREVIEW_SESSION_KEY);
        if (!(stored instanceof BookImportPreview preview) || !preview.token().equals(token)) {
            redirectAttributes.addFlashAttribute("error", "Your import preview has expired. Upload the CSV again.");
            return "redirect:/books/import";
        }
        if (preview.duplicateCount() > 0 && !skipDuplicates) {
            model.addAttribute("preview", preview);
            model.addAttribute("error", "Review the duplicate rows and explicitly confirm that they should be skipped.");
            return "books/import";
        }
        BookImportSummary summary = bookImportService.importValidRows(preview);
        session.removeAttribute(IMPORT_PREVIEW_SESSION_KEY);
        redirectAttributes.addFlashAttribute("summary", summary);
        return "redirect:/books/import/result";
    }

    @GetMapping("/import/result")
    public String importResult(Model model) {
        if (!model.containsAttribute("summary")) return "redirect:/books/import";
        return "books/import-result";
    }


    @GetMapping("/{id}")
    public String showBookDetails(@PathVariable Long id, Model model) {
        model.addAttribute("book", bookService.getBookById(id));
        return "books/detail";
    }

    @GetMapping("/add")
    public String showAddForm(Model model) {
        model.addAttribute("book", new BookDTO());
        model.addAttribute("categories", bookService.getCategories());
        return "books/add";
    }

    @PostMapping("/add")
    public String addBook(@Valid @ModelAttribute("book") BookDTO book,
                          BindingResult bindingResult, Model model,
                          RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("categories", bookService.getCategories());
            return "books/add";
        }
        try {
            bookService.addBook(book);
        } catch (RuntimeException ex) {
            model.addAttribute("error", ex.getMessage());
            model.addAttribute("categories", bookService.getCategories());
            return "books/add";
        }
        redirectAttributes.addFlashAttribute("success", "Book added successfully.");
        return "redirect:/books";
    }

    @GetMapping("/edit/{id}")
    public String showEditForm(@PathVariable Long id, Model model) {
        model.addAttribute("book", bookService.getBookById(id));
        model.addAttribute("categories", bookService.getCategories());
        return "books/edit";
    }

    @PutMapping("/update/{id}")
    public String updateBook(@PathVariable Long id, @Valid @ModelAttribute("book") BookDTO book,
                             BindingResult bindingResult, Model model,
                             RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("categories", bookService.getCategories());
            return "books/edit";
        }
        try {
            bookService.updateBook(id, book);
        } catch (RuntimeException ex) {
            model.addAttribute("error", ex.getMessage());
            model.addAttribute("categories", bookService.getCategories());
            return "books/edit";
        }
        redirectAttributes.addFlashAttribute("success", "Book updated successfully.");
        return "redirect:/books";
    }

    @PostMapping("/delete/{id}")
    public String deleteBook(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            bookService.deleteBook(id);
            redirectAttributes.addFlashAttribute("success", "Book deleted successfully.");
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/books";
    }
}
