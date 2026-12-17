package io.visionbank.preprod.staffuser.model;

import io.visionbank.preprod.staffuser.model.ColumnSpec.Type;

import java.util.List;

/**
 * The five staff-plane tables of the entitlements service (Liquibase changesets 025, 026, 027, 028, 029), in an
 * order where every table comes after the tables its foreign keys point at.
 * <p>
 * NOT copied from the CSVs: created_at, updated_at, created_by, updated_by, deleted_by.
 */
public final class StaffTables {

    private StaffTables() {
    }

    public static List<TableSpec> all() {
        return List.of(
                TableSpec.builder().table("staff_module").csvFile("staff_module.csv").audited(true).columns(List.of(
                        col("id", Type.UUID, true, null, null, true),
                        col("name", Type.TEXT, true, null, null, false),
                        col("module_slug", Type.TEXT, false, null, null, false),
                        col("module_type", Type.TEXT, true, "other", null, false),
                        flag("is_active", true),
                        flag("is_deleted", false))).build(),

                TableSpec.builder().table("staff_role").csvFile("staff_role.csv").audited(true).columns(List.of(
                        col("id", Type.UUID, true, null, null, true),
                        col("name", Type.TEXT, true, null, null, false),
                        col("role_type", Type.TEXT, false, null, null, false),
                        col("status", Type.TEXT, true, "ACTIVE", null, false),
                        flag("is_active", true),
                        flag("is_deleted", false))).build(),

                TableSpec.builder().table("staff_role_module_permission").csvFile("staff_role_module_permission.csv")
                        .audited(true).columns(List.of(
                        col("id", Type.UUID, true, null, null, true),
                        col("role_id", Type.UUID, true, null, "staff_role", false),
                        col("module_id", Type.UUID, true, null, "staff_module", false),
                        col("permission", Type.SMALLINT, true, null, null, false),
                        flag("is_active", true),
                        flag("is_deleted", false))).build(),

                // No id and no audit columns: the primary key is (role_id, group_ref).
                TableSpec.builder().table("staff_role_directory_group").csvFile("staff_role_directory_group.csv")
                        .audited(false).columns(List.of(
                        col("role_id", Type.UUID, true, null, "staff_role", true),
                        col("group_ref", Type.TEXT, true, null, null, true))).build(),

                TableSpec.builder().table("staff_user_role").csvFile("staff_user_role.csv").audited(true).columns(List.of(
                        col("id", Type.UUID, true, null, null, true),
                        col("staff_ref", Type.UUID, true, null, null, false),
                        col("role_id", Type.UUID, true, null, "staff_role", false),
                        flag("is_active", true),
                        flag("is_deleted", false))).build());
    }

    private static ColumnSpec col(String name, Type type, boolean required, Object def, String references, boolean key) {
        return ColumnSpec.builder().name(name).type(type).required(required).defaultValue(def)
                .references(references).key(key).build();
    }

    private static ColumnSpec flag(String name, boolean def) {
        return col(name, Type.BOOLEAN, true, def, null, false);
    }
}
