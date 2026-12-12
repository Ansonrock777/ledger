# Init scripts run once

_Draft by Claude, to be rewritten by Anson._

Scripts in /docker-entrypoint-initdb.d run only on the first start of an empty volume; changing them later does nothing until the volume is recreated.

- Where in this repo: db/init/01-roles.sh
- Proved by: db-reset.ps1 note
