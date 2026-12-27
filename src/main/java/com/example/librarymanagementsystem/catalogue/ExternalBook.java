package com.example.librarymanagementsystem.catalogue;

import java.util.List;

public record ExternalBook(
        String provider,
        String providerId,
        String title,
        List<String> authors,
        List<String> isbns,
        String description,
        String coverUrl,
        Integer publicationYear,
        Access access,
        String previewUrl,
        String readingUrl) {
    public enum Access { METADATA_ONLY, PREVIEW, OPEN_ACCESS_CANDIDATE, BORROWING_REQUIRED }

    public ExternalBook {
        authors = authors == null ? List.of() : List.copyOf(authors);
        isbns = isbns == null ? List.of() : List.copyOf(isbns);
        description = description == null ? "" : description;
        coverUrl = coverUrl == null ? "" : coverUrl;
        access = access == null ? Access.METADATA_ONLY : access;
        previewUrl = previewUrl == null ? "" : previewUrl;
        readingUrl = readingUrl == null ? "" : readingUrl;
    }
}
