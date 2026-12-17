# Init scripts run once

_Draft by Claude, to be rewritten by Anson._

Setup happens only on the very first day, when the drawer is empty.

**Example:** The starting script makes the database once. Restarting later does not run it again, so user 1's data stays.

- Where in this repo: db/init/01-roles.sh
- Proved by: db-reset.ps1 note
