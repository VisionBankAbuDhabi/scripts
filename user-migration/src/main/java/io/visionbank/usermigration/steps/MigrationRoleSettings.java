package io.visionbank.usermigration.steps;

import java.util.UUID;

/**
 * The fixed values for the per-CIF admin role created by Step 4. Change them here, in one place.
 */
public final class MigrationRoleSettings {

    /** Name given to the role of every CIF. */
    public static final String ROLE_NAME = "migrationUserRole";

    /** Template (default) role every migrationUserRole is created from: app_role.template_role_id. */
    public static final UUID TEMPLATE_ROLE_ID = UUID.fromString("84ac05a7-8f06-4cef-9bbb-dd5bfd80783e");

    /** app_role.type (RoleType enum name). */
    public static final String ROLE_TYPE = "admin_user";

    /** app_role.status. */
    public static final String ROLE_STATUS = "ACTIVE";

    /** role_module_permission.permission given on every live module: 7 = view (1) + initiate (2) + approve (4). */
    public static final short PERMISSION_ALL = 7;

    private MigrationRoleSettings() {
    }
}
