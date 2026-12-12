# Environment variables and .env

_Draft by Claude, to be rewritten by Anson._

Settings and passwords come from the environment, never the code. Compose and the app read .env, which is never committed; .env.example shows the names.

- Where in this repo: `.env.example`, application.yml
- Proved by: gitleaks in CI
