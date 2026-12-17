-- LOCAL TEST ONLY. The tables as the loader expects them (inferred from its column list); the real database has
-- its own schema (created by the service's Liquibase). Runs once, as the postgres admin, when the container is first created.
CREATE ROLE loader LOGIN PASSWORD 'loader' NOSUPERUSER NOCREATEDB NOCREATEROLE;
CREATE DATABASE accounts;

\connect accounts
REVOKE CREATE ON SCHEMA public FROM PUBLIC;
CREATE TABLE gl_code_config (
  id varchar PRIMARY KEY, gl_code text NOT NULL, account_type_name text NOT NULL, purpose text NOT NULL,
  is_active boolean NOT NULL DEFAULT true, is_deleted boolean NOT NULL DEFAULT false,
  created_at timestamptz NOT NULL, updated_at timestamptz, created_by text, updated_by text, deleted_by text);

GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA public TO loader;
