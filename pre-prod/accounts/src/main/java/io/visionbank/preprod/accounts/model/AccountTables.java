package io.visionbank.preprod.accounts.model;

import io.visionbank.preprod.accounts.model.ColumnSpec.Type;

import java.util.List;

/**
 * The accounts-service tables this loader fills (Liquibase change-set-07102026-1): gl_code_config.
 * Note its id is a VARCHAR (the service uses string UUIDs), so it is read as text, not as a UUID.
 * <p>
 * NOT copied from the CSV: created_at, updated_at (the DB sets now()), created_by, updated_by, deleted_by.
 */
public final class AccountTables {

    private AccountTables() {
    }

    public static List<TableSpec> all() {
        return List.of(
                TableSpec.builder().table("gl_code_config").csvFile("gl_code_config.csv").audited(true).columns(List.of(
                        col("id", Type.TEXT, true, true),
                        col("gl_code", Type.TEXT, true, false),
                        col("account_type_name", Type.TEXT, true, false),
                        col("purpose", Type.TEXT, true, false),
                        flag("is_active", true),
                        flag("is_deleted", false))).build());
    }

    private static ColumnSpec col(String name, Type type, boolean required, boolean key) {
        return ColumnSpec.builder().name(name).type(type).required(required).key(key).build();
    }

    private static ColumnSpec flag(String name, boolean def) {
        return ColumnSpec.builder().name(name).type(Type.BOOLEAN).required(true).defaultValue(def).build();
    }
}
