-- LOCAL TEST ONLY. Minimal tables inferred from the columns the migration reads and writes; the real databases have
-- their own schema. Runs once, as the postgres admin, when the container is first created.
CREATE ROLE migrator LOGIN PASSWORD 'migrator' NOSUPERUSER NOCREATEDB NOCREATEROLE;
CREATE DATABASE entitlements;
CREATE DATABASE identity;

\connect entitlements
REVOKE CREATE ON SCHEMA public FROM PUBLIC;
CREATE TABLE module (
  id uuid PRIMARY KEY, name text, module_slug text, module_type text,
  is_authority_matrix_enabled boolean, is_limit_enabled boolean, access_type text, account_types jsonb,
  is_active boolean, is_deleted boolean, created_at timestamptz, created_by text,
  updated_at timestamptz, updated_by text, deleted_by text);
CREATE TABLE app_role (
  id uuid PRIMARY KEY, name text, type text, cif text, template_role_id uuid, status text,
  is_active boolean, is_deleted boolean, created_at timestamptz, created_by text,
  updated_at timestamptz, updated_by text, deleted_by text);
CREATE TABLE role_module_permission (
  id uuid PRIMARY KEY, role_id uuid, module_id uuid, permission smallint,
  is_active boolean, is_deleted boolean, created_at timestamptz, created_by text,
  updated_at timestamptz, updated_by text, deleted_by text);
CREATE TABLE app_limits (
  id uuid PRIMARY KEY, entity_type text, entity_id text, cif text, limit_type text, module_id uuid,
  account_number text, limit_currency text, min_limit numeric, max_limit numeric, max_transactions integer,
  is_active boolean, is_deleted boolean, created_at timestamptz, created_by text,
  updated_at timestamptz, updated_by text, deleted_by text);
CREATE TABLE user_app_role (
  id uuid PRIMARY KEY, user_id uuid, cif_id text, app_role_id uuid,
  is_active boolean, is_deleted boolean, created_at timestamptz, created_by text,
  updated_at timestamptz, updated_by text, deleted_by text);
CREATE TABLE permission_unit (
  id uuid PRIMARY KEY, user_id uuid, cif text, module_id uuid, permission smallint, account_number text,
  has_all_account_access boolean,
  is_active boolean, is_deleted boolean, created_at timestamptz, created_by text,
  updated_at timestamptz, updated_by text, deleted_by text);

CREATE TABLE authority_matrix (
  id uuid PRIMARY KEY, module_id uuid NOT NULL, cif text NOT NULL,
  is_active boolean, is_deleted boolean, created_at timestamptz, created_by text,
  updated_at timestamptz, updated_by text, deleted_by text);
CREATE TABLE authority_matrix_scenario (
  id uuid PRIMARY KEY, authority_matrix_id uuid NOT NULL, min_limit numeric NOT NULL, max_limit numeric,
  limit_currency char(3) NOT NULL, approval_hierarchy_type varchar(16), required_approvals smallint,
  total_approval_levels smallint NOT NULL,
  is_active boolean, is_deleted boolean, created_at timestamptz, created_by text,
  updated_at timestamptz, updated_by text, deleted_by text);
CREATE TABLE authority_matrix_scenario_group (
  id uuid PRIMARY KEY, authority_matrix_scenario_id uuid NOT NULL, group_type varchar(16) NOT NULL,
  group_ids uuid[], approval_level smallint NOT NULL,
  is_active boolean, is_deleted boolean, created_at timestamptz, created_by text,
  updated_at timestamptz, updated_by text, deleted_by text);

-- Existing reference data, loaded from the template CSVs (what the real DB already has before the migration).
COPY module (id, name, module_slug, is_active, is_deleted, created_at, updated_at, created_by, updated_by, deleted_by,
             module_type, is_authority_matrix_enabled, access_type, is_limit_enabled, account_types)
  FROM '/seed/modules-template.csv' WITH (FORMAT csv, HEADER true, NULL 'NULL');
COPY app_role (id, name, type, cif, template_role_id, status, is_active, is_deleted, created_at, updated_at,
               created_by, updated_by, deleted_by)
  FROM '/seed/roles-template.csv' WITH (FORMAT csv, HEADER true, NULL 'NULL');
COPY role_module_permission (id, role_id, module_id, permission, is_active, is_deleted, created_at, updated_at,
                             created_by, updated_by, deleted_by)
  FROM '/seed/role-permissions-template.csv' WITH (FORMAT csv, HEADER true, NULL 'NULL');

GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA public TO migrator;

\connect identity
REVOKE CREATE ON SCHEMA public FROM PUBLIC;
CREATE SEQUENCE user_id_seq START 1;
CREATE TABLE customer_identity (
  customer_ref uuid PRIMARY KEY, user_handle bytea, user_id text, email text, full_name text, mobile_e164 text,
  status text, created_at timestamptz, updated_at timestamptz, email_verified_at timestamptz,
  phone_verified_at timestamptz, last_login_at timestamptz, previous_login_at timestamptz, first_name text,
  last_name text, gender text, document_number text, national_id_number text, nationality text,
  issue_date date, expiry_date date, date_of_birth date);
CREATE TABLE membership (
  cif text, customer_ref uuid, user_id text, roles text[], state text, approval_source text, proposed_by text,
  proposed_at timestamptz, activated_at timestamptz, suspended_at timestamptz, suspended_by text,
  suspension_reason text, deleted_at timestamptz, deleted_by text, PRIMARY KEY (cif, customer_ref));
GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA public TO migrator;
GRANT USAGE, SELECT ON SEQUENCE user_id_seq TO migrator;
