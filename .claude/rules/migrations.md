---
paths:
  - "**/db/migration/**"
---

# Migration rules (Flyway)

- Never edit a migration that has been applied or committed. Add a new `V<n>__description.sql` file instead.
- Migrations run as the owner role (`ledger_owner`). The app runs as `ledger_app` with no DELETE or TRUNCATE rights.
- Keep `.sql` files with LF line endings (`.gitattributes` handles this).
- Destructive migrations (dropping tables or columns, deleting data) need Anson's yes first.
