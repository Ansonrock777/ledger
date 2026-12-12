# Authentication vs authorisation, BOLA/IDOR

_Draft by Claude, to be rewritten by Anson._

Authentication answers who you are (401 if unknown); authorisation answers what you may do (403 if not allowed). BOLA/IDOR is reading someone else's object by changing an id in the URL; every account endpoint compares the owner with the logged-in user.

- Where in this repo: `SecurityConfig`, `AccountController.requireReadable`
- Proved by: SecurityTest
