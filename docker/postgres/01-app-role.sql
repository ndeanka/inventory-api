-- Runs once as a superuser when a Postgres data volume is first created.
-- The app connects as inventory_app, which is neither superuser nor BYPASSRLS, so row-level security applies.
-- Development credentials only: rotate the password for any shared or production database.

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'inventory_app') THEN
        CREATE ROLE inventory_app LOGIN PASSWORD 'inventory_app'
            NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;
    END IF;
END
$$;

DO $$
BEGIN
    EXECUTE format('GRANT CONNECT ON DATABASE %I TO inventory_app', current_database());
END
$$;

GRANT USAGE ON SCHEMA public TO inventory_app;
