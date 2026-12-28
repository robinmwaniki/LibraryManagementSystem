(() => {
    const input = document.querySelector('[data-isbn-scanner-input]');
    if (!input) return;
    const start = document.querySelector('[data-isbn-camera-start]');
    const stopButton = document.querySelector('[data-isbn-camera-stop]');
    const video = document.querySelector('[data-isbn-camera-video]');
    const status = document.querySelector('[data-isbn-scanner-status]');
    let stream = null, frame = null;

    const say = message => { if (status) status.textContent = message; };
    const stop = () => {
        if (frame) cancelAnimationFrame(frame);
        frame = null;
        if (stream) stream.getTracks().forEach(track => track.stop());
        stream = null;
        if (video) video.srcObject = null;
        if (start) start.disabled = false;
        if (stopButton) stopButton.hidden = true;
    };
    const emit = value => {
        const isbn = (value || '').replace(/[\s-]/g, '').toUpperCase();
        if (!/^(?:\d{13}|\d{9}[0-9X])$/.test(isbn)) {
            say('Enter or scan a 10- or 13-character ISBN.');
            return;
        }
        input.value = isbn;
        document.dispatchEvent(new CustomEvent('isbn-scanned', { detail: { isbn } }));
        const isbnField = document.getElementById('isbn');
        if (isbnField) isbnField.value = isbn;
        const select = document.getElementById('bookId');
        if (select) {
            const option = [...select.options].find(item =>
                (item.dataset.isbn || '').replace(/[\s-]/g, '').toUpperCase() === isbn);
            if (option) {
                select.value = option.value;
                say('Matching catalogue title selected.');
            } else say('No available catalogue copy matches this ISBN. Check stock or add the book first.');
        }
        const cards = [...document.querySelectorAll('.borrowing-card')];
        if (cards.length) {
            const match = cards.find(card =>
                (card.dataset.isbn || '').replace(/[\s-]/g, '').toUpperCase() === isbn);
            if (match) {
                match.scrollIntoView({ behavior: 'smooth', block: 'center' });
                match.classList.add('border-primary', 'border-3');
                say('Matching active loan highlighted. Confirm the member and book before returning.');
            } else say('No active loan with this ISBN is shown for the selected member.');
        }
        if (isbnField) {
            fetch('/api/isbn/' + encodeURIComponent(isbn), { headers: { Accept: 'application/json' } })
                .then(async response => {
                    if (response.status === 404) throw new Error('No metadata found. Complete the book details manually.');
                    if (!response.ok) throw new Error('ISBN lookup unavailable. Complete the book details manually.');
                    return response.json();
                })
                .then(book => {
                    for (const [id, value] of Object.entries({
                        title: book.title, author: book.author, publisher: book.publisher,
                        publicationYear: book.publicationYear
                    })) {
                        const field = document.getElementById(id);
                        if (field && value != null && value !== '' && !field.value.trim()) field.value = value;
                    }
                    const source = typeof book.metadataSource === 'string' && book.metadataSource.trim()
                        ? book.metadataSource.trim() : 'metadata provider';
                    const summary = book.title
                        ? 'Book details found. Review the populated fields before saving.'
                        : 'ISBN found, but some details are missing. Complete the form manually.';
                    say(summary + ' Metadata source: ' + source
                        + '. Preview availability does not grant full-text distribution rights.');
                })
                .catch(error => say(error.message));
        }
    };

    input.addEventListener('keydown', event => {
        if (event.key === 'Enter') { event.preventDefault(); emit(input.value); }
    });
    if (stopButton) stopButton.addEventListener('click', stop);
    if (start) start.addEventListener('click', async () => {
        if (!('BarcodeDetector' in window)) {
            say('Camera scanning is not supported in this browser. Use a USB scanner or type the ISBN.');
            return;
        }
        if (!navigator.mediaDevices?.getUserMedia) {
            say('Camera access requires HTTPS or localhost. Use a USB scanner or type the ISBN.');
            return;
        }
        try {
            const detector = new BarcodeDetector({ formats: ['ean_13'] });
            stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: { ideal: 'environment' } } });
            video.srcObject = stream;
            video.hidden = false;
            await video.play();
            start.disabled = true;
            if (stopButton) stopButton.hidden = false;
            say('Camera active. Hold the barcode inside the frame.');
            const scan = async () => {
                if (!stream) return;
                try {
                    const codes = await detector.detect(video);
                    if (codes.length) { emit(codes[0].rawValue); stop(); return; }
                } catch (_) { say('Could not read barcode. Try better lighting or a USB scanner.'); }
                frame = requestAnimationFrame(scan);
            };
            scan();
        } catch (_) {
            stop();
            say('Camera permission was denied or the camera is unavailable. Use a USB scanner or type the ISBN.');
        }
    });
    window.addEventListener('pagehide', stop);
})();
