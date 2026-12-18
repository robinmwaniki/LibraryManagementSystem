(() => {
  const placeholder = '/images/book-placeholder.svg';
  const coverHost = 'https://covers.openlibrary.org/b/isbn/';
  const input = document.getElementById('isbn');
  const preview = document.querySelector('[data-book-cover-preview]');
  if (!input || !preview) return;

  const updatePreview = () => {
    const isbn = input.value.replace(/[^0-9Xx]/g, '').toUpperCase();
    if (!/^(?:\\d{13}|\\d{9}[0-9X])$/.test(isbn)) {
      preview.onerror = null;
      preview.src = placeholder;
      preview.alt = 'Book cover unavailable until a valid ISBN is entered';
      return;
    }
    preview.onerror = () => {
      preview.onerror = null;
      preview.src = placeholder;
      preview.alt = 'No cover image is available for this ISBN';
    };
    preview.src = coverHost + isbn + '-M.jpg?default=false';
    preview.alt = 'Cover preview for ISBN ' + isbn;
  };

  input.addEventListener('input', updatePreview);
  input.addEventListener('change', updatePreview);
  updatePreview();
})();
