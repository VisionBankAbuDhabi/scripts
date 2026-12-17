-- LOCAL TEST ONLY. The tables as the loader expects them (inferred from its column list); the real database has
-- its own schema (created by the service's Liquibase). Runs once, as the postgres admin, when the container is first created.
CREATE ROLE loader LOGIN PASSWORD 'loader' NOSUPERUSER NOCREATEDB NOCREATEROLE;
CREATE DATABASE entitlements;

\connect entitlements
REVOKE CREATE ON SCHEMA public FROM PUBLIC;
CREATE TABLE staff_module (
  id uuid PRIMARY KEY, name text NOT NULL, module_slug text, module_type text NOT NULL DEFAULT 'other',
  is_active boolean NOT NULL DEFAULT true, is_deleted boolean NOT NULL DEFAULT false,
  created_at timestamptz NOT NULL, updated_at timestamptz, created_by text, updated_by text, deleted_by text);
CREATE TABLE staff_role (
  id uuid PRIMARY KEY, name text NOT NULL, role_type text, status text NOT NULL DEFAULT 'ACTIVE',
  is_active boolean NOT NULL DEFAULT true, is_deleted boolean NOT NULL DEFAULT false,
  created_at timestamptz NOT NULL, updated_at timestamptz, created_by text, updated_by text, deleted_by text);
CREATE TABLE staff_role_module_permission (
  id uuid PRIMARY KEY, role_id uuid NOT NULL REFERENCES staff_role (id), module_id uuid NOT NULL REFERENCES staff_module (id),
  permission smallint NOT NULL,
  is_active boolean NOT NULL DEFAULT true, is_deleted boolean NOT NULL DEFAULT false,
  created_at timestamptz NOT NULL, updated_at timestamptz, created_by text, updated_by text, deleted_by text);
CREATE TABLE staff_role_directory_group (
  role_id uuid NOT NULL REFERENCES staff_role (id), group_ref text NOT NULL, PRIMARY KEY (role_id, group_ref));
CREATE TABLE staff_user_role (
  id uuid PRIMARY KEY, staff_ref uuid NOT NULL, role_id uuid NOT NULL REFERENCES staff_role (id),
  is_active boolean NOT NULL DEFAULT true, is_deleted boolean NOT NULL DEFAULT false,
  created_at timestamptz NOT NULL, updated_at timestamptz, created_by text, updated_by text, deleted_by text);

GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA public TO loader;
