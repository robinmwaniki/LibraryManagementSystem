package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.DigitalTitle;
import com.example.librarymanagementsystem.repository.DigitalTitleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@Service
@lombok.extern.slf4j.Slf4j
@RequiredArgsConstructor
@Transactional
public class DigitalContentService {
    private static final long MAX_BYTES = 25L * 1024 * 1024;
    private static final long MAX_EPUB_ENTRY_BYTES = 25L * 1024 * 1024;
    private static final long MAX_EPUB_UNCOMPRESSED_BYTES = 100L * 1024 * 1024;
    private static final int MAX_EPUB_ENTRIES = 2_000;
    private static final int MAX_EPUB_METADATA_BYTES = 1024 * 1024;
    private static final Pattern ROOTFILE_PATH = Pattern.compile("full-path\\s*=\\s*[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);
    private final DigitalTitleRepository titles;
    private final ObjectProvider<DigitalContentStorage> storageProvider;
    private final AuditService audit;

    public void upload(Long titleId, MultipartFile file) {
        DigitalTitle title = activeTitle(titleId);
        requireDistributableRights(title);
        if (title.getFormat() == DigitalTitle.Format.EXTERNAL_LINK) {
            throw new IllegalArgumentException("External-link titles cannot accept uploaded content.");
        }
        if (file == null || file.isEmpty() || file.getSize() > MAX_BYTES) {
            throw new IllegalArgumentException("Choose a non-empty PDF or EPUB file up to 25 MB.");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new IllegalArgumentException("The uploaded file could not be read.", ex);
        }
        if (bytes.length == 0 || bytes.length > MAX_BYTES) {
            throw new IllegalArgumentException("The uploaded file must be between 1 byte and 25 MB.");
        }
        String contentType = validateContent(title.getFormat(), bytes);
        String previousKey = title.getStorageKey();
        String extension = title.getFormat() == DigitalTitle.Format.PDF ? ".pdf" : ".epub";
        String key = "digital-titles/" + titleId + "/" + UUID.randomUUID() + extension;
        DigitalContentStorage storage = requireStorage();
        storage.put(key, bytes, contentType);
        try {
            title.setStorageKey(key);
            title.setStoredContentType(contentType);
            title.setStoredContentLength((long) bytes.length);
            titles.save(title);
            audit.record("DIGITAL_CONTENT_UPLOADED", "DIGITAL_TITLE", titleId, null,
                    "format=" + title.getFormat() + ",bytes=" + bytes.length + ",rights=" + title.getRightsStatus());
            deleteReplacedContentAfterCommit(previousKey, key, storage);
        } catch (RuntimeException ex) {
            try { storage.delete(key); } catch (RuntimeException ignored) { /* retain original failure */ }
            throw ex;
        }
    }

    @Transactional
    public Content openForMember(Long titleId) {
        DigitalTitle title = activeTitle(titleId);
        requireDistributableRights(title);
        if (title.getFormat() == DigitalTitle.Format.EXTERNAL_LINK
                || title.getStorageKey() == null || title.getStoredContentType() == null
                || title.getStoredContentLength() == null) {
            throw new IllegalStateException("Digital content is not available for this title.");
        }
        audit.record("DIGITAL_CONTENT_ACCESSED", "DIGITAL_TITLE", titleId, null,
                "format=" + title.getFormat() + ",rights=" + title.getRightsStatus());
        InputStream stream = requireStorage().open(title.getStorageKey());
        return new Content(stream, title.getStoredContentType(), title.getStoredContentLength(),
                title.getFormat() == DigitalTitle.Format.PDF ? "application/pdf" : "application/epub+zip",
                title.getId(), title.getFormat());
    }

    private void deleteReplacedContentAfterCommit(String previousKey, String replacementKey,
                                                  DigitalContentStorage storage) {
        if (previousKey == null || previousKey.isBlank() || previousKey.equals(replacementKey)) return;
        Runnable cleanup = () -> {
            try { storage.delete(previousKey); }
            catch (RuntimeException ex) { log.warn("Unable to remove superseded digital content after replacement."); }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { cleanup.run(); }
            });
        } else cleanup.run();
    }

    private DigitalTitle activeTitle(Long id) {
        return titles.findById(id).filter(DigitalTitle::isActive)
                .orElseThrow(() -> new IllegalArgumentException("Digital title was not found."));
    }

    private void requireDistributableRights(DigitalTitle title) {
        if (title.getRightsStatus() != DigitalTitle.RightsStatus.PUBLIC_DOMAIN
                && title.getRightsStatus() != DigitalTitle.RightsStatus.OPEN_ACCESS) {
            throw new IllegalStateException("A verified public-domain or open-access title is required for file access.");
        }
        if (title.getRightsEvidenceUrl() == null || title.getRightsEvidenceUrl().isBlank()) {
            throw new IllegalStateException("Rights evidence is required before file access.");
        }
    }

    private String validateContent(DigitalTitle.Format format, byte[] bytes) {
        if (format == DigitalTitle.Format.PDF) {
            if (bytes.length < 5 || bytes[0] != '%' || bytes[1] != 'P' || bytes[2] != 'D'
                    || bytes[3] != 'F' || bytes[4] != '-') {
                throw new IllegalArgumentException("The uploaded file is not a valid PDF.");
            }
            return "application/pdf";
        }
        if (format == DigitalTitle.Format.EPUB) {
            validateEpub(bytes);
            return "application/epub+zip";
        }
        throw new IllegalArgumentException("Only PDF and EPUB content can be uploaded.");
    }

    private void validateEpub(byte[] bytes) {
        Set<String> entryNames = new HashSet<>();
        long totalUncompressed = 0;
        int entryCount = 0;
        String containerXml = null;
        Set<String> packageDocuments = new HashSet<>();

        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                entryCount++;
                if (entryCount > MAX_EPUB_ENTRIES) throw invalidEpub();
                String name = entry.getName();
                validateEpubEntryName(name);
                if (!entryNames.add(name)) throw invalidEpub();
                if (entryCount == 1 && (!"mimetype".equals(name)
                        || entry.getMethod() != ZipEntry.STORED || entry.getSize() != 20)) throw invalidEpub();
                if (entry.isDirectory()) {
                    zip.closeEntry();
                    continue;
                }

                boolean capture = entryCount == 1 || "META-INF/container.xml".equals(name) || name.endsWith(".opf");
                ByteArrayOutputStream captured = capture ? new ByteArrayOutputStream() : null;
                long entryBytes = 0;
                byte[] buffer = new byte[8192];
                int read;
                while ((read = zip.read(buffer)) != -1) {
                    entryBytes += read;
                    totalUncompressed += read;
                    if (entryBytes > MAX_EPUB_ENTRY_BYTES || totalUncompressed > MAX_EPUB_UNCOMPRESSED_BYTES) {
                        throw invalidEpub();
                    }
                    if (captured != null) {
                        if (captured.size() + read > MAX_EPUB_METADATA_BYTES) throw invalidEpub();
                        captured.write(buffer, 0, read);
                    }
                }
                if (entryCount == 1 && !"application/epub+zip".equals(captured.toString(StandardCharsets.US_ASCII))) {
                    throw invalidEpub();
                }
                if ("META-INF/container.xml".equals(name)) containerXml = captured.toString(StandardCharsets.UTF_8);
                if (name.endsWith(".opf")) {
                    String candidate = captured.toString(StandardCharsets.UTF_8);
                    if (candidate.contains("<package")) packageDocuments.add(name);
                }
                zip.closeEntry();
            }
        } catch (IOException ex) {
            throw new IllegalArgumentException("The uploaded archive is not a valid EPUB file.", ex);
        }

        if (entryCount < 3 || containerXml == null || packageDocuments.isEmpty() || !containerXml.contains("<rootfile")) {
            throw invalidEpub();
        }
        Matcher matcher = ROOTFILE_PATH.matcher(containerXml);
        if (!matcher.find()) throw invalidEpub();
        String referencedPackage = matcher.group(1);
        validateEpubEntryName(referencedPackage);
        if (!packageDocuments.contains(referencedPackage)) throw invalidEpub();
    }

    private void validateEpubEntryName(String name) {
        if (name == null || name.isBlank() || name.startsWith("/") || name.startsWith("\\")
                || name.contains("\\") || name.matches("^[A-Za-z]:.*")) throw invalidEpub();
        for (String segment : name.split("/")) {
            if ("..".equals(segment) || ".".equals(segment)) throw invalidEpub();
        }
    }

    private IllegalArgumentException invalidEpub() {
        return new IllegalArgumentException("The uploaded archive is not a valid or safely bounded EPUB file.");
    }

    private DigitalContentStorage requireStorage() {
        DigitalContentStorage storage = storageProvider.getIfAvailable();
        if (storage == null) {
            throw new IllegalStateException("Private digital storage is not configured. Content upload and reading are disabled.");
        }
        return storage;
    }

    public record Content(InputStream stream, String contentType, long contentLength,
                          String responseType, Long titleId, DigitalTitle.Format format) {}
}
