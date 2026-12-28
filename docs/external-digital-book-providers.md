# External digital-book discovery providers

The authenticated endpoint `GET /api/digital-library/discovery?query={query}&limit={limit}` searches four independent catalogue providers:

- Google Books volumes API — bibliographic metadata and Google-hosted preview links.
- Open Library Search API — bibliographic metadata, cover identifiers and work detail links.
- Gutendex / Project Gutenberg — catalogue records and provider-hosted ebook format links.
- Internet Archive Advanced Search — digitized-item metadata and item detail links.

The backend normalizes provider results into `ExternalBook` records and includes provider identifiers, ISBNs where available, attribution, and an access classification. A failed provider is reported in `unavailableProviders`; successful providers still contribute results. Matching records are deduplicated by ISBN where present, otherwise by normalized title and first author.

Each provider can be independently disabled with the corresponding environment variable:

- `LIBRARY_CATALOGUE_GOOGLE_BOOKS_ENABLED`
- `LIBRARY_CATALOGUE_OPEN_LIBRARY_ENABLED`
- `LIBRARY_CATALOGUE_GUTENBERG_ENABLED`
- `LIBRARY_CATALOGUE_INTERNET_ARCHIVE_ENABLED`

External calls use bounded connection and read timeouts, configurable through `LIBRARY_CATALOGUE_CONNECT_TIMEOUT` and `LIBRARY_CATALOGUE_READ_TIMEOUT`.

## Rights and reading restrictions

Discovery metadata is not a licence to reproduce or serve a book. Google Books previews remain provider previews. Open Library and Internet Archive search results link to provider detail pages and do not assert that a lending copy is currently available. Gutenberg results are marked as open-access candidates only; public-domain status can vary by jurisdiction. None of these provider results are automatically imported into the library's locally hosted reader or granted a local download entitlement. A librarian must verify rights evidence before a title is added to the library's rights-controlled digital collection.
