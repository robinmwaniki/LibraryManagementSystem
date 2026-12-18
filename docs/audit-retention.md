# Audit history retention and handling

## Current application policy

- Audit events are append-only through the application. The repository exposes reads and inserts only; audit columns are marked non-updatable.
- There is no user-facing edit or delete operation and no automatic purge job.
- Events remain in the database until an authorised operational retention policy is approved and implemented. This avoids silently deleting investigation evidence.
- Access to audit search and CSV export is restricted to administrators.
- CSV exports are limited to the 10,000 newest events matching the selected filters. The response includes the total matching count and whether the export was truncated.

## Data minimisation

- Audit summaries must contain only the minimum information needed to explain the operation.
- Passwords, tokens, cookies, authorization values and similar credential material are redacted by `AuditService`.
- Do not place member contact details, payment credentials, secrets or full request bodies in before/after summaries.
- CSV export quotes fields and neutralises spreadsheet formula initiators to reduce formula-injection risk.

## Operational retention review

Before introducing a retention or purge schedule, the library operator should approve a documented period based on operational, contractual and applicable legal requirements. The review should specify:
1. which event categories are retained and for how long;
2. who may approve archival or deletion;
3. how immutable archives and backups are protected;
4. how deletion is recorded without rewriting the original audit history; and
5. how restoration and access to archived evidence are tested.

Until that policy is approved, retain events and protect them through the normal PostgreSQL backup and access-control procedures. Do not manually edit or delete audit rows as a routine application workflow.
