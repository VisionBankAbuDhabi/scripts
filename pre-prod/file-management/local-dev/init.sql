-- LOCAL TEST ONLY. The tables as the loader expects them (inferred from its column list); the real database has
-- its own schema (created by the service's Liquibase). Runs once, as the postgres admin, when the container is first created.
CREATE ROLE loader LOGIN PASSWORD 'loader' NOSUPERUSER NOCREATEDB NOCREATEROLE;
CREATE DATABASE file_management;

\connect file_management
REVOKE CREATE ON SCHEMA public FROM PUBLIC;
CREATE TABLE file_schemas (
  id uuid PRIMARY KEY, name text NOT NULL UNIQUE, description text, columns_json text, registered_by text,
  active boolean NOT NULL DEFAULT true, created_at timestamptz NOT NULL, updated_at timestamptz);
CREATE TABLE pdf_templates (
  id uuid PRIMARY KEY, name text NOT NULL UNIQUE, description text, template_content text, registered_by text,
  active boolean NOT NULL DEFAULT true, created_at timestamptz NOT NULL, updated_at timestamptz,
  document_type text, jurisdiction text, version integer);

GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA public TO loader;
