# Database transactions (all or nothing)

_Draft by Claude, to be rewritten by Anson._

Do all the steps, or do none of them.

**Example:** User 1 pays user 2. If the computer dies halfway, user 1 still has their money and user 2 got nothing.

- Where in this repo: `TransferService.post` (@Transactional)
- Proved by: CrashIT (T4), insufficient-funds tests
