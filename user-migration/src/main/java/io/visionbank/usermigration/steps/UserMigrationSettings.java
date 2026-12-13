package io.visionbank.usermigration.steps;

import java.util.Set;

/**
 * Fixed values and legacy-status vocabulary for Step 5 (users). Change them here, in one place.
 * The status sets are lower-case; a legacy status that is in neither set counts as "other" (= blocked).
 * A missing (null/blank) status counts as active. A dry run prints every distinct legacy status found, so
 * these sets can be checked against the real data before a real run.
 */
public final class UserMigrationSettings {

    /** app_role.type of the default CSA role (the template role: cif is null) users are mapped to. */
    public static final String CSA_APP_ROLE_TYPE = "corporate_super_user";

    /** membership.roles value for a CSA user. */
    public static final String MEMBERSHIP_ROLE_CSA = "corporate_super_admin";

    /** membership.roles value for every other user. */
    public static final String MEMBERSHIP_ROLE_OTHER = MigrationRoleSettings.ROLE_NAME;

    /** Legacy statuses (ENT_USER.status, ENT_USER_CUSTOMER.application_status) that mean "active". */
    public static final Set<String> ACTIVE_STATUSES = Set.of("active");

    /** Legacy statuses that mean "invited, not yet active". */
    public static final Set<String> PENDING_STATUSES = Set.of("pending", "invited", "new", "unverified");

    /** Country code (digits, no +) used to turn local phone numbers into E.164. */
    public static final String DEFAULT_COUNTRY_CODE = "971";

    /** membership.proposed_by when the legacy link has no created_by. */
    public static final String FALLBACK_ACTOR = "migration";


    /** app_limits.limit_currency for every migrated limit. */
    public static final String LIMIT_CURRENCY = "USD";
    public static final String LIMIT_ENTITY_USER = "user";
    public static final String LIMIT_ENTITY_CORPORATE = "corporate";
    public static final String LIMIT_ENTITY_BANK = "bank";
    /** entity_id of every bank limit. */
    public static final String BANK_ENTITY_ID = "bank";
    /** Bank limits are set only for these modules (new module_slug: Other Bank Transfer, Bulk Transfer Template, Deposit Creation). */
    public static final java.util.Set<String> BANK_LIMIT_MODULE_SLUGS =
            java.util.Set.of("other_bank_transfer", "bulk_transfer_template", "deposits_creation");
    public static final String LIMIT_TYPE_DAILY = "daily_total";
    public static final String LIMIT_TYPE_PER_TRANSACTION = "per_transaction";
    /** Minimum of every per-transaction limit row (legacy has none). */
    public static final java.math.BigDecimal PER_TRANSACTION_MIN = java.math.BigDecimal.ONE;

    private UserMigrationSettings() {
    }
}
