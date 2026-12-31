-- Migration 0002: allow 'expired' state in connection_requests
-- SQLite CHECK constraints can't be altered, so this is a no-op migration
-- (SQLite accepts any TEXT value regardless; the app enforces valid states)
SELECT 1;
