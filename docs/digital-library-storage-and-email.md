# Digital content storage and email delivery

## Private digital content

The application uses an S3-compatible object-storage adapter. Neon Object Storage, AWS S3, Cloudflare R2 and private MinIO deployments can be used without changing application code.

The storage adapter is disabled by default. Until all storage settings are present, file upload and reading fail closed; the application does not fall back to its ephemeral filesystem or expose an object URL.

Configure these Render environment variables only after creating a **private** bucket:

| Variable | Purpose |
| --- | --- |
| `LIBRARY_DIGITAL_STORAGE_ENABLED` | Set to `true` after the bucket and credentials are ready |
| `LIBRARY_DIGITAL_STORAGE_ENDPOINT` | S3-compatible endpoint; blank for AWS S3 |
| `LIBRARY_DIGITAL_STORAGE_REGION` | Provider region (Cloudflare R2 uses `auto`) |
| `LIBRARY_DIGITAL_STORAGE_BUCKET` | Existing private bucket name |
| `LIBRARY_DIGITAL_STORAGE_ACCESS_KEY` | Dedicated bucket-scoped access key |
| `LIBRARY_DIGITAL_STORAGE_SECRET_KEY` | Secret for that key |
| `LIBRARY_DIGITAL_STORAGE_PATH_STYLE` | Usually `true` for R2 and MinIO |

For Neon Object Storage, use the branch's S3 endpoint and region returned by Neon, set path-style access to `true`, and create a private bucket. The configured Render service uses the Neon `library-management-system` project's `main` branch and private `library-digital-content` bucket. Its dedicated credential is limited to storage read/write and expires on 24 March 2027.

For Cloudflare R2, the endpoint format is `https://<account-id>.r2.cloudflarestorage.com`. Create an R2 API token scoped only to the chosen bucket with object read, write and delete permissions. Do not enable public bucket access, public custom domains, or public object ACLs. The application streams content through its authenticated endpoint; it does not return bucket URLs or signed public links. The Render service's storage environment variables have been saved without triggering a deploy; they take effect on the next application deployment.

For AWS S3, keep Block Public Access enabled and use a dedicated IAM user/role restricted to the one bucket and the required object operations. Enable bucket versioning if recovery from accidental replacement is required. Never reuse an administrator/root key.

The upload API accepts PDF or EPUB files up to 25 MB. It validates the file signature/container, generates opaque object keys, stores no original filename, and requires an approved rights review plus evidence URL. `PUBLIC_DOMAIN` and `OPEN_ACCESS` titles can be read without a loan. `LIBRARY_LICENSED` and `LIBRARY_OWNED` titles require a configured loan period and concurrent-reader limit, and every content, reading-progress, and bookmark request must be backed by the authenticated reader account's active loan. Single HTTP byte ranges are supported for browser PDF viewers (`206 Partial Content`, `Content-Range`, `Accept-Ranges: bytes`); invalid or unsatisfiable ranges return `416`. Each range request repeats rights, loan and access-audit checks. `LINK_ONLY` titles cannot accept uploaded content. Rights evidence still requires librarian verification; a URL alone is not legal clearance.

- Staff upload: `POST /api/digital-titles/{id}/content` as multipart field `file`.
- Staff removal: `POST /digital-library/manage/{id}/remove-content`; the workflow clears the database object reference, records `DIGITAL_CONTENT_REMOVED`, and deletes the private object only after the database transaction commits. Replacing an existing file also records a replacement audit event and removes the superseded object after commit. Archiving a title only disables access; it does not remove its stored file.
- Antivirus: when a scanner is configured, uploads are blocked on scanner errors or detections. Without a scanner, uploads continue with an explicit warning; production deployments should enable a reachable scanner if their security policy requires malware scanning.
- Member reading: `GET /api/digital-titles/{id}/content`; each request is authorized server-side and streamed from private storage with `Cache-Control: no-store`.
- Storage keys and provider credentials are never included in digital-title API responses.

## Email delivery

SMTP configuration is already supported. Set the following variables only after verifying the mailbox/provider credentials:

| Variable | Purpose |
| --- | --- |
| `MAIL_HOST` | SMTP hostname |
| `MAIL_PORT` | Usually `587` for STARTTLS |
| `MAIL_USERNAME` | SMTP username |
| `MAIL_PASSWORD` | SMTP password or provider app password |
| `MAIL_FROM` | Verified sender address |
| `LIBRARY_NOTIFICATIONS_ENABLED` | Set to `true` only after a successful SMTP test |

For Gmail, use `smtp.gmail.com`, port `587`, STARTTLS, and a Google App Password for an account with 2-Step Verification. A normal Google account password should not be used. Do not commit credentials or put them in issue comments. SMTP retries and duplicate prevention are handled by the notification queue; delivery remains disabled until configuration is complete.
