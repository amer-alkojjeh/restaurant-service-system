-- ARCHIVED LEGACY SCRIPT: DESTRUCTIVE.
-- This script drops every table in the current PostgreSQL schema.
-- It is intentionally stored outside Flyway's configured migration locations.
-- Do not execute it against any database containing data.
DO $$ DECLARE
    r RECORD;
BEGIN
    -- drop all tables
    FOR r IN (SELECT tablename FROM pg_tables WHERE schemaname = current_schema()) LOOP
        EXECUTE 'DROP TABLE IF EXISTS ' || quote_ident(r.tablename) || ' CASCADE';
    END LOOP;
END $$;
