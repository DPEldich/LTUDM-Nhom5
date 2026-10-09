-- Run through psql, not pgAdmin Query Tool: \password is a psql command.
\set ON_ERROR_STOP on
-- Never modify a previously existing database or role.
DO $$
BEGIN
  IF EXISTS (SELECT 1 FROM pg_database WHERE datname = 'algovisual')
     OR EXISTS (SELECT 1 FROM pg_roles WHERE rolname IN ('algovisual_app', 'algovisual_migrator')) THEN
    RAISE EXCEPTION 'AlgoVisual database/role already exists. Stop and review existing setup; nothing overwritten.';
  END IF;
END $$;
CREATE ROLE algovisual_migrator LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION;
CREATE ROLE algovisual_app LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION;
CREATE DATABASE algovisual OWNER algovisual_migrator;
REVOKE ALL ON DATABASE algovisual FROM PUBLIC;
GRANT CONNECT ON DATABASE algovisual TO algovisual_app;
\connect algovisual
REVOKE CREATE ON SCHEMA public FROM PUBLIC;
GRANT USAGE ON SCHEMA public TO algovisual_app;
-- Prompts do not echo passwords or put plaintext in this file or command arguments.
\password algovisual_migrator
\password algovisual_app
\echo Setup complete. Configure local credentials; business migrations are a later BE-05 step.
