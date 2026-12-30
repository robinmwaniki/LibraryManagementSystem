package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.DigitalTitle;
import com.example.librarymanagementsystem.repository.DigitalTitleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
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
import java.io.StringReader;
import java.util.Map;
import java.util.HashMap;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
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
    private final DigitalTitleRepository titles;
    private final ObjectProvider<DigitalContentStorage> storageProvider;
    private final AuditService audit;
    private DigitalContentScanner scanner;
    private DigitalLoanService digitalLoans;

    @Autowired(required = false)
    public void setScanner(DigitalContentScanner scanner) { this.scanner = scanner; }

    @Autowired(required = false)
    public void setDigitalLoans(DigitalLoanService digitalLoans) { this.digitalLoans = digitalLoans; }

    public void upload(Long titleId, MultipartFile file) {
        upload(titleId, file, null);
    }

    public void upload(Long titleId, MultipartFile file, String actor) {
        DigitalTitle title = activeTitleForUpdate(titleId);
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
        scanBeforeStore(titleId, bytes);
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
            if (previousKey != null && !previousKey.isBlank()) {
                audit.record("DIGITAL_CONTENT_REPLACED", "DIGITAL_TITLE", titleId,
                        "object=private,format=" + title.getFormat(),
                        "object=replaced,format=" + title.getFormat());
            }
            audit.record("DIGITAL_CONTENT_UPLOADED", "DIGITAL_TITLE", titleId, actor,
                    "format=" + title.getFormat() + ",bytes=" + bytes.length + ",rights=" + title.getRightsStatus());
            deleteReplacedContentAfterCommit(previousKey, key, storage);
        } catch (RuntimeException ex) {
            try { storage.delete(key); } catch (RuntimeException ignored) { /* retain original failure */ }
            throw ex;
        }
    }

    /**
     * Remove a private object without exposing its key. The database reference and audit
     * event commit first; object deletion runs only after commit so a failed database
     * transaction cannot leave a live catalogue record pointing at a deleted object.
     */
    public void remove(Long titleId, String actor) {
        DigitalTitle title = titleForUpdate(titleId);
        String previousKey = title.getStorageKey();
        if (previousKey == null || previousKey.isBlank()) {
            throw new IllegalStateException("This digital title has no stored file to remove.");
        }
        DigitalContentStorage storage = requireStorage();
        String format = String.valueOf(title.getFormat());
        title.setStorageKey(null);
        title.setStoredContentType(null);
        title.setStoredContentLength(null);
        titles.save(title);
        audit.record("DIGITAL_CONTENT_REMOVED", "DIGITAL_TITLE", titleId,
                "object=private,format=" + format,
                "object=removed,format=" + format + ",requestedBy=" + (actor == null ? "unknown" : actor));
        deleteReplacedContentAfterCommit(previousKey, null, storage);
    }

    @Transactional
    public Content openForMember(Long titleId) {
        return openForMember(titleId, null);
    }

    @Transactional
    public Content openForMember(Long titleId, String username) {
        return openForMember(titleId, username, null);
    }

    @Transactional
    public Content openForMember(Long titleId, String username, String rangeHeader) {
        DigitalTitle title = activeTitle(titleId);
        requireDistributableRights(title);
        if (isLoanControlled(title)) {
            if (digitalLoans == null) throw new IllegalStateException("Digital loan access is unavailable.");
            digitalLoans.requireActiveLoan(username, titleId);
        }
        if (title.getFormat() == DigitalTitle.Format.EXTERNAL_LINK
                || title.getStorageKey() == null || title.getStorageKey().isBlank()
                || title.getStoredContentType() == null || title.getStoredContentLength() == null
                || title.getStoredContentLength() <= 0) {
            throw new IllegalStateException("Digital content is not available for this title.");
        }
        String expectedContentType = title.getFormat() == DigitalTitle.Format.PDF
                ? "application/pdf" : "application/epub+zip";
        if (!expectedContentType.equals(title.getStoredContentType())) {
            throw new IllegalStateException("Stored digital content format does not match the catalogue title.");
        }
        long totalLength = title.getStoredContentLength();
        ByteRange range = rangeHeader == null || rangeHeader.isBlank()
                ? null : parseRange(rangeHeader, totalLength);
        audit.record("DIGITAL_CONTENT_ACCESSED", "DIGITAL_TITLE", titleId, username,
                "format=" + title.getFormat() + ",rights=" + title.getRightsStatus()
                        + (range == null ? ",delivery=full" : ",delivery=range"));
        InputStream stream = range == null
                ? requireStorage().open(title.getStorageKey())
                : requireStorage().openRange(title.getStorageKey(), range.start(), range.end());
        long responseLength = range == null ? totalLength : range.end() - range.start() + 1;
        return new Content(stream, title.getStoredContentType(), responseLength,
                title.getFormat() == DigitalTitle.Format.PDF ? "application/pdf" : "application/epub+zip",
                title.getId(), title.getFormat(), totalLength,
                range == null ? null : range.start(), range == null ? null : range.end());
    }

    private void scanBeforeStore(Long titleId, byte[] bytes) {
        if (scanner == null) {
            log.warn("Digital content upload for title {} is proceeding without antivirus scanning because no scanner is configured.", titleId);
            return;
        }
        DigitalContentScanner.ScanResult result = scanner.scan(bytes);
        if (result == null) {
            throw new IllegalStateException("Antivirus scanner returned no result; the upload was blocked.");
        }
        if (!result.clean()) {
            log.warn("Digital content upload for title {} was blocked by antivirus scanning.", titleId);
            throw new IllegalArgumentException("The uploaded file was flagged by antivirus scanning.");
        }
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

    /**
     * Serialize content replacement for a title. Without the row lock, two uploads can
     * both replace the same object reference and leave one newly uploaded object orphaned.
     * The fallback preserves compatibility with repositories/test doubles that do not
     * provide a row for the locking query.
     */
    private DigitalTitle titleForUpdate(Long id) {
        return titles.findByIdForUpdate(id).or(() -> titles.findById(id))
                .orElseThrow(() -> new IllegalArgumentException("Digital title was not found."));
    }

    private DigitalTitle activeTitleForUpdate(Long id) {
        return titles.findByIdForUpdate(id).or(() -> titles.findById(id))
                .filter(DigitalTitle::isActive)
                .orElseThrow(() -> new IllegalArgumentException("Digital title was not found."));
    }

    private void requireDistributableRights(DigitalTitle title) {
        if (title.getRightsReviewStatus() != DigitalTitle.RightsReviewStatus.APPROVED) {
            throw new IllegalStateException("Digital distribution rights must be approved by an administrator before content access.");
        }
        if (title.getRightsEvidenceUrl() == null || title.getRightsEvidenceUrl().isBlank()) {
            throw new IllegalStateException("Rights evidence is required before file access.");
        }
        boolean openAccess = title.getRightsStatus() == DigitalTitle.RightsStatus.PUBLIC_DOMAIN
                || title.getRightsStatus() == DigitalTitle.RightsStatus.OPEN_ACCESS;
        if (!openAccess && !isLoanControlled(title)) {
            throw new IllegalStateException("This title does not have an approved full-text access policy.");
        }
        if (isLoanControlled(title) && (title.getLoanPeriodDays() == null || title.getLoanPeriodDays() < 1 || title.getLoanPeriodDays() > 3650
                || title.getMaxConcurrentReaders() == null || title.getMaxConcurrentReaders() < 1 || title.getMaxConcurrentReaders() > 1000)) {
            throw new IllegalStateException("A loan period and concurrent-reader limit must be configured for this title.");
        }
    }

    private boolean isLoanControlled(DigitalTitle title) {
        return title.getRightsStatus() == DigitalTitle.RightsStatus.LIBRARY_LICENSED
                || title.getRightsStatus() == DigitalTitle.RightsStatus.LIBRARY_OWNED;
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
        Map<String, String> packageDocuments = new HashMap<>();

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
                    packageDocuments.put(name, captured.toString(StandardCharsets.UTF_8));
                }
                zip.closeEntry();
            }
        } catch (IOException ex) {
            throw new IllegalArgumentException("The uploaded archive is not a valid EPUB file.", ex);
        }

        if (entryCount < 3 || containerXml == null || packageDocuments.isEmpty()) throw invalidEpub();

        Document container = parseEpubXml(containerXml);
        NodeList rootfiles = container.getElementsByTagNameNS("*", "rootfile");
        if (rootfiles.getLength() == 0) throw invalidEpub();
        boolean matchingPackageFound = false;
        for (int index = 0; index < rootfiles.getLength(); index++) {
            Node rootfile = rootfiles.item(index);
            Node pathAttribute = rootfile.getAttributes() == null ? null
                    : rootfile.getAttributes().getNamedItem("full-path");
            if (pathAttribute == null) continue;
            String referencedPackage = pathAttribute.getNodeValue();
            validateEpubEntryName(referencedPackage);
            String packageXml = packageDocuments.get(referencedPackage);
            if (packageXml == null) continue;
            Document packageDocument = parseEpubXml(packageXml);
            if (!"package".equals(localName(packageDocument.getDocumentElement()))) continue;
            if (packageDocument.getElementsByTagNameNS("*", "metadata").getLength() == 0
                    || packageDocument.getElementsByTagNameNS("*", "manifest").getLength() == 0
                    || packageDocument.getElementsByTagNameNS("*", "spine").getLength() == 0) continue;
            matchingPackageFound = true;
            break;
        }
        if (!matchingPackageFound) throw invalidEpub();
    }

    private Document parseEpubXml(String xml) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            var builder = factory.newDocumentBuilder();
            builder.setErrorHandler(new DefaultHandler() {
                @Override public void fatalError(org.xml.sax.SAXParseException exception) throws SAXException {
                    throw exception;
                }
            });
            return builder.parse(new InputSource(new StringReader(xml)));
        } catch (Exception ex) {
            throw invalidEpub();
        }
    }

    private String localName(Node node) {
        return node.getLocalName() == null ? node.getNodeName() : node.getLocalName();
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

    private ByteRange parseRange(String header, long totalLength) {
        if (header == null || !header.startsWith("bytes=") || header.indexOf(',') >= 0) {
            throw new InvalidByteRangeException(totalLength);
        }
        String value = header.substring("bytes=".length()).trim();
        int separator = value.indexOf('-');
        if (separator < 0 || separator != value.lastIndexOf('-')) throw new InvalidByteRangeException(totalLength);
        String first = value.substring(0, separator).trim();
        String last = value.substring(separator + 1).trim();
        try {
            long start;
            long end;
            if (first.isEmpty()) {
                long suffixLength = Long.parseLong(last);
                if (suffixLength <= 0) throw new InvalidByteRangeException(totalLength);
                start = Math.max(0, totalLength - suffixLength);
                end = totalLength - 1;
            } else {
                start = Long.parseLong(first);
                end = last.isEmpty() ? totalLength - 1 : Long.parseLong(last);
                if (start < 0 || start >= totalLength || end < start) {
                    throw new InvalidByteRangeException(totalLength);
                }
                end = Math.min(end, totalLength - 1);
            }
            return new ByteRange(start, end);
        } catch (NumberFormatException ex) {
            throw new InvalidByteRangeException(totalLength);
        }
    }

    private record ByteRange(long start, long end) {}

    public static final class InvalidByteRangeException extends RuntimeException {
        private final long totalLength;
        public InvalidByteRangeException(long totalLength) {
            super("The requested byte range is not satisfiable.");
            this.totalLength = totalLength;
        }
        public long getTotalLength() { return totalLength; }
    }

    public record Content(InputStream stream, String contentType, long contentLength,
                          String responseType, Long titleId, DigitalTitle.Format format,
                          long totalLength, Long rangeStart, Long rangeEnd) {
        public Content(InputStream stream, String contentType, long contentLength,
                       String responseType, Long titleId, DigitalTitle.Format format) {
            this(stream, contentType, contentLength, responseType, titleId, format,
                    contentLength, null, null);
        }
        public boolean partial() { return rangeStart != null && rangeEnd != null; }
    }
}
