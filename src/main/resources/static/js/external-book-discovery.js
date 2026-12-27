(() => {
    const form = document.getElementById("external-book-discovery-form");
    if (!form) return;

    const queryInput = document.getElementById("external-book-query");
    const searchButton = document.getElementById("external-book-search-button");
    const status = document.getElementById("external-book-discovery-status");
    const results = document.getElementById("external-book-discovery-results");

    const providerNames = {
        "google-books": "Google Books",
        "open-library": "Open Library",
        "gutenberg": "Project Gutenberg",
        "internet-archive": "Internet Archive"
    };

    function element(tag, className, text) {
        const node = document.createElement(tag);
        if (className) node.className = className;
        if (text !== undefined) node.textContent = text;
        return node;
    }

    function renderBook(book) {
        const column = element("div", "col-md-6 col-xl-4");
        const card = element("article", "card h-100");
        const body = element("div", "card-body d-flex flex-column");
        const title = element("h3", "h6", book.title || "Untitled record");
        const authors = element("p", "small text-secondary", (book.authors || []).join(", ") || "Author not listed");
        const source = element("p", "small mb-2", "Source: " + (providerNames[book.provider] || book.provider || "External catalogue"));
        const description = element("p", "small flex-grow-1", book.description || "No description supplied by the provider.");
        const accessLabels = {
            METADATA_ONLY: "Catalogue record only — reading access not confirmed",
            PREVIEW: "Provider preview available",
            OPEN_ACCESS_CANDIDATE: "Provider ebook found — verify local rights before reuse",
            BORROWING_REQUIRED: "Provider lending terms apply"
        };
        const access = element("span", "badge text-bg-light border align-self-start mb-3",
            accessLabels[book.access] || accessLabels.METADATA_ONLY);

        if (book.coverUrl) {
            const image = element("img", "img-fluid rounded mb-3");
            image.src = book.coverUrl;
            image.alt = "Cover of " + (book.title || "book");
            image.loading = "lazy";
            image.style.maxHeight = "180px";
            image.style.objectFit = "contain";
            image.style.objectPosition = "left center";
            body.append(image);
        }

        body.append(source, title, authors, description, access);
        const target = book.previewUrl || book.readingUrl;
        if (target) {
            const link = element("a", "btn btn-outline-primary mt-auto",
                book.access === "PREVIEW" ? "Open provider preview" :
                    book.access === "OPEN_ACCESS_CANDIDATE" ? "Open provider ebook" : "View provider record");
            link.href = target;
            link.target = "_blank";
            link.rel = "noopener noreferrer";
            body.append(link);
        }
        card.append(body);
        column.append(card);
        return column;
    }

    form.addEventListener("submit", async (event) => {
        event.preventDefault();
        const query = queryInput.value.trim();
        if (query.length < 2 || query.length > 120) {
            status.textContent = "Enter between 2 and 120 characters.";
            return;
        }

        searchButton.disabled = true;
        status.textContent = "Searching the four external collections…";
        results.replaceChildren();
        try {
            const params = new URLSearchParams({ query, limit: "8" });
            const response = await fetch("/api/digital-library/discovery?" + params.toString(), {
                method: "GET",
                headers: { "Accept": "application/json" },
                credentials: "same-origin"
            });
            const payload = await response.json();
            if (!response.ok) {
                status.textContent = payload.message || "External catalogue search is temporarily unavailable.";
                return;
            }

            const books = Array.isArray(payload.books) ? payload.books : [];
            const unavailable = Array.isArray(payload.unavailableProviders) ? payload.unavailableProviders : [];
            if (books.length) {
                books.forEach(book => results.append(renderBook(book)));
                status.textContent = books.length + " result(s) found.";
            } else {
                status.textContent = "No matching records were returned by the available providers.";
            }
            if (unavailable.length) {
                const names = unavailable.map(id => providerNames[id] || id).join(", ");
                status.textContent += " Temporarily unavailable: " + names + ".";
            }
        } catch (error) {
            status.textContent = "Could not reach the external catalogue providers. Please try again.";
        } finally {
            searchButton.disabled = false;
        }
    });
})();
