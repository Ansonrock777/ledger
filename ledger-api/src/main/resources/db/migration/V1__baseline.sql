-- V1: baseline. Proves Flyway runs as the owner role and records its history.
-- Tables arrive from V2 onwards (M1.1). Never edit this file once committed; add V2, V3, ...
-- Roles and default privileges are created by db/init/01-roles.sh (dev) and the same
-- script inside the Testcontainers database (tests).
COMMENT ON SCHEMA public IS 'Ledger schema, managed by Flyway migrations';
