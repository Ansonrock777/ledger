# Authentication vs authorisation, BOLA/IDOR

_Draft by Claude, to be rewritten by Anson._

First "who are you?", then "are you allowed?".

**Example:** User 2 logs in as user 2. If they change the number in the address to see user 1's account, the app says no.

- Where in this repo: `SecurityConfig`, `AccountController.requireReadable`
- Proved by: SecurityTest
