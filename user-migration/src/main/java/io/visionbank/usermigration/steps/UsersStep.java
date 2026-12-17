package io.visionbank.usermigration.steps;

import io.visionbank.usermigration.destination.model.NewAppLimit;
import io.visionbank.usermigration.destination.model.NewAppRole;
import io.visionbank.usermigration.destination.model.NewCustomerIdentity;
import io.visionbank.usermigration.destination.model.NewMembership;
import io.visionbank.usermigration.destination.model.NewModule;
import io.visionbank.usermigration.destination.model.NewPermissionUnit;
import io.visionbank.usermigration.destination.model.NewUserAppRole;
import io.visionbank.usermigration.destination.repository.NewAppLimitRepository;
import io.visionbank.usermigration.destination.repository.NewAppRoleRepository;
import io.visionbank.usermigration.destination.repository.NewCustomerIdentityRepository;
import io.visionbank.usermigration.destination.repository.NewMembershipRepository;
import io.visionbank.usermigration.destination.repository.NewModuleRepository;
import io.visionbank.usermigration.destination.repository.NewPermissionUnitRepository;
import io.visionbank.usermigration.destination.repository.NewUserAppRoleRepository;
import io.visionbank.usermigration.input.CifFileReader;
import io.visionbank.usermigration.input.NationalityFileReader;
import io.visionbank.usermigration.input.ModuleMapFileReader;
import io.visionbank.usermigration.mapping.LimitMapping;
import io.visionbank.usermigration.mapping.UserMapping;
import io.visionbank.usermigration.source.model.LegacyEntityLimit;
import io.visionbank.usermigration.source.model.LegacyUser;
import io.visionbank.usermigration.source.model.LegacyUserLimit;
import io.visionbank.usermigration.source.model.LegacyUserCustomer;
import io.visionbank.usermigration.source.repository.LegacyCustomerLookup;
import io.visionbank.usermigration.source.repository.LegacyUserCustomerRepository;
import io.visionbank.usermigration.source.repository.LegacyEntityLimitRepository;
import io.visionbank.usermigration.source.repository.LegacyUserLimitRepository;
import io.visionbank.usermigration.source.repository.LegacyUserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Step 5: migrate corporate limits, users and their role assignment, for the CIFs in a CSV/XLSX.
 * Usage: {@code --steps=4 --cifs-file=/path/cifs.csv --module-map-file=/path/module-map.xlsx} (the CIF file is the
 * same as step 4).
 *
 * <p>Per CIF: find the legacy customer by {@code CUS_CUSTOMER.rim_no}, then its users through
 * {@code ENT_USER_CUSTOMER}. Then, per user:
 * <ul>
 *   <li><b>identity DB:</b> one {@code customer_identity} (customer_ref = the legacy user id, readable
 *       user_id from the service's sequence) and one {@code membership} per (cif, user). Passwords, TOTP, passkeys
 *       and devices are not migrated: users get an activation link;</li>
 *   <li><b>entitlements DB:</b> one {@code user_app_role} (ENT_USER.is_super_admin = true gives the default CSA role,
 *       anyone else that CIF's migrationUserRole) and one {@code permission_unit} per live active module with
 *       permission 7 (all-account access on account-based modules), plus the CIF's corporate limits (first, before its users) and the user's limits as {@code app_limits} (a CSA gets the CIF's corporate limits copied as their user limits instead of their own legacy limits)
 *       (each legacy limit row becomes a daily_total and a per_transaction row, in USD; the module comes from the
 *       module map file). Not written for memberships that are DELETED.</li>
 * </ul>
 * Each CIF is written in two transactions, identity then entitlements (no transaction spans the two DBs). Ids are
 * derived, so a rerun updates the same rows; the readable user_id of an existing user is kept. Run it before
 * go-live: a rerun overwrites profile fields. A dry run writes nothing, does not advance the
 * user-id sequence, and logs a summary including every distinct legacy status found.
 */
@Slf4j
@Component
public class UsersStep implements MigrationStep {

    private static final int BATCH_SIZE = 1000;
    private static final int HANDLE_BYTES = 32;
    private static final SecureRandom RANDOM = new SecureRandom();

    /** Country name (upper case) -> countryId, loaded from {@code --nationality-file} at the start of a run. */
    private Map<String, String> nationalities = Map.of();

    /**
     * Email (lower case) -> customer_ref of the identity already created by this migration (earlier CIFs, earlier runs,
     * or earlier in this run). A later user with the same email is linked to it instead of getting a new identity.
     */
    private Map<String, UUID> emailToRef = new HashMap<>();

    private final LegacyCustomerLookup customers;
    private final LegacyUserRepository users;
    private final LegacyUserCustomerRepository links;
    private final NewAppRoleRepository appRoles;
    private final NewModuleRepository modules;
    private final NewCustomerIdentityRepository identities;
    private final NewMembershipRepository memberships;
    private final NewUserAppRoleRepository userAppRoles;
    private final NewPermissionUnitRepository permissionUnits;
    private final LegacyUserLimitRepository legacyLimits;
    private final LegacyEntityLimitRepository legacyEntityLimits;
    private final NewAppLimitRepository appLimits;
    private final PlatformTransactionManager identityTx;
    private final PlatformTransactionManager entitlementsTx;

    public UsersStep(LegacyCustomerLookup customers,
                     LegacyUserRepository users,
                     LegacyUserCustomerRepository links,
                     NewAppRoleRepository appRoles,
                     NewModuleRepository modules,
                     NewCustomerIdentityRepository identities,
                     NewMembershipRepository memberships,
                     NewUserAppRoleRepository userAppRoles,
                     NewPermissionUnitRepository permissionUnits,
                     LegacyUserLimitRepository legacyLimits,
                     LegacyEntityLimitRepository legacyEntityLimits,
                     NewAppLimitRepository appLimits,
                     @Qualifier("identityTransactionManager") PlatformTransactionManager identityTx,
                     @Qualifier("entitlementsTransactionManager") PlatformTransactionManager entitlementsTx) {
        this.customers = customers;
        this.users = users;
        this.links = links;
        this.appRoles = appRoles;
        this.modules = modules;
        this.identities = identities;
        this.memberships = memberships;
        this.userAppRoles = userAppRoles;
        this.permissionUnits = permissionUnits;
        this.legacyLimits = legacyLimits;
        this.legacyEntityLimits = legacyEntityLimits;
        this.appLimits = appLimits;
        this.identityTx = identityTx;
        this.entitlementsTx = entitlementsTx;
    }

    @Override
    public int order() {
        return 5;
    }


    @Override
    public java.util.List<StepOption> options() {
        return java.util.List.of(new StepOption("cifs-file", "CIF list file (.csv/.xlsx, one column: cif)", true, "cifs"),
                new StepOption("module-map-file", "Module map file (.csv/.xlsx: new module id + Legacy DB module slug)", true, "module-map"),
                new StepOption("nationality-file", "Nationality master (.csv/.xlsx: countryId + displayName), maps passport nationality to its country id", true, "nationality-master"));
    }

    @Override
    public String title() {
        return "Migrate users and role assignment";
    }

    @Override
    public void run(StepContext context) {
        Path file = context.option("cifs-file").map(Path::of).orElseThrow(() -> new IllegalArgumentException(
                "Step 5 needs --cifs-file=/path/to/cifs.csv (or .xlsx) with a single column 'cif'"));
        List<String> cifs = CifFileReader.read(file);
        Map<String, UUID> moduleMap = ModuleMaps.load(context, order(), modules);
        Path nationalityFile = context.option("nationality-file").map(Path::of).orElseThrow(() -> new IllegalArgumentException(
                "Step 5 needs --nationality-file=/path/to/nationality-master.csv (countryId + displayName columns)"));
        nationalities = NationalityFileReader.read(nationalityFile);
        log.info("Nationality master: {} country names from {}", nationalities.size(), nationalityFile);
        boolean dryRun = context.isDryRun();

        // Everything the per-user work depends on is checked before any write.
        UUID csaRoleId = findCsaRoleId();
        Map<String, UUID> migrationRoleIds = findMigrationRoleIds(cifs);
        List<NewModule> liveModules = modules.findLiveActiveWithAccessType();
        if (liveModules.isEmpty()) {
            throw new IllegalStateException("No live and active modules found. Run step 1 first.");
        }
        Map<UUID, String> userIdByRef = identities.findUserIdsByCustomerRef();
        // Only identities this migration created count: their customer_ref is a legacy user id. Others are not checked.
        Set<UUID> legacyUserIds = users.findAllIds();
        emailToRef = new HashMap<>();
        identities.findEmailsByCustomerRef().forEach((ref, email) -> {
            if (legacyUserIds.contains(ref)) {
                emailToRef.merge(email, ref, (a, b) -> a.toString().compareTo(b.toString()) <= 0 ? a : b);
            }
        });
        log.info("{} emails already have an identity created by this migration", emailToRef.size());

        UsersReport report = new UsersReport("Step 5 (users) summary");
        Set<UUID> migratedRefs = new HashSet<>();
        for (String cif : cifs) {
            report.count("cifs in file");
            processCif(cif, csaRoleId, migrationRoleIds.get(cif), liveModules, moduleMap, userIdByRef, migratedRefs, report, dryRun);
        }
        report.log(log);
        if (dryRun) {
            log.info("[dry-run] nothing was written to the databases, the user-id sequence was not advanced; "
                    + "the rows are in the CSV files");
        }
    }

    private void processCif(String cif, UUID csaRoleId, UUID migrationRoleId, List<NewModule> liveModules,
                            Map<String, UUID> moduleMap, Map<UUID, String> userIdByRef, Set<UUID> migratedRefs, UsersReport report, boolean dryRun) {
        List<UUID> customerIds = customers.findIdsByCif(cif);
        if (customerIds.size() != 1) {
            report.count(customerIds.isEmpty() ? "cifs unknown in legacy (skipped)" : "cifs duplicated in legacy (skipped)");
            report.problem("cif " + cif + ": " + (customerIds.isEmpty() ? "no CUS_CUSTOMER with this rim_no"
                    : customerIds.size() + " CUS_CUSTOMER rows with this rim_no"));
            return;
        }
        UUID customerId = customerIds.get(0);

        // Corporate limits come first for each CIF, before any user is processed.
        List<NewAppLimit> newAppLimits = new ArrayList<>();
        List<LegacyEntityLimit> corporateLimits = legacyEntityLimits.findCorporateLimits(customerId);
        LimitRows.build("corporate limit", UserMigrationSettings.LIMIT_ENTITY_CORPORATE, cif, cif,
                corporateLimits, moduleMap, id -> true, newAppLimits, report);
        Map<UUID, LegacyUser> usersById = users.findByCustomerId(customerId).stream()
                .collect(Collectors.toMap(LegacyUser::getId, u -> u, (a, b) -> a));
        Map<UUID, LegacyUserCustomer> linkByUser = chooseLinks(links.findByCustomerId(customerId), report);
        // A CSA gets the CIF's corporate limits as user limits, so their own legacy limits are not needed; the
        // legacy user limits are only read when the CIF has at least one non-CSA user.
        boolean anyNonCsa = usersById.values().stream().anyMatch(u -> !Boolean.TRUE.equals(u.getIsSuperAdmin()));
        Map<UUID, List<LegacyUserLimit>> limitsByUser = !anyNonCsa ? Map.of()
                : legacyLimits.findByCustomerId(customerId).stream().filter(l -> l.getUserId() != null)
                .collect(Collectors.groupingBy(LegacyUserLimit::getUserId));

        List<NewCustomerIdentity> newIdentities = new ArrayList<>();
        List<NewMembership> newMemberships = new ArrayList<>();
        List<NewUserAppRole> newUserAppRoles = new ArrayList<>();
        List<NewPermissionUnit> newPermissionUnits = new ArrayList<>();

        // Oldest legacy user first (then by id), so which user "owns" a repeated email is the same on every run.
        List<Map.Entry<UUID, LegacyUserCustomer>> ordered = new ArrayList<>(linkByUser.entrySet());
        ordered.sort(java.util.Comparator
                .comparing((Map.Entry<UUID, LegacyUserCustomer> e) -> usersById.get(e.getKey()) == null ? null
                        : usersById.get(e.getKey()).getCreatedOn(), java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder()))
                .thenComparing(e -> e.getKey().toString()));
        Set<UUID> refsInThisCif = new HashSet<>();

        for (Map.Entry<UUID, LegacyUserCustomer> entry : ordered) {
            LegacyUser user = usersById.get(entry.getKey());
            LegacyUserCustomer link = entry.getValue();
            if (user == null) {
                report.count("links without a legacy user (skipped)");
                report.problem("cif " + cif + ": link " + link.getId() + " points to a missing user");
                continue;
            }
            String reason = UserMapping.rejectReason(user);
            if (reason != null) {
                report.rejectedUser(user.getId(), reason);
                continue;
            }

            UUID ownRef = UserMapping.customerRef(user.getId());
            String email = UserMapping.normalisedEmail(user);
            // Same email as an identity this migration already created (any CIF): no new identity, only a membership.
            UUID ref = ownRef;
            boolean linkedByEmail = false;
            if (email != null && !userIdByRef.containsKey(ownRef)) {
                UUID existing = emailToRef.get(email);
                if (existing != null && userIdByRef.get(existing) != null) {
                    ref = existing;
                    linkedByEmail = true;
                }
            }
            if (!refsInThisCif.add(ref)) {
                // Two legacy users of this CIF share an email: one membership per (cif, customer) only; the second is ignored.
                report.count("repeated email within the same cif (second user ignored)");
                continue;
            }
            boolean firstTimeSeen = !linkedByEmail && migratedRefs.add(ref);
            String userId = userIdByRef.get(ref);
            if (userId == null) {
                userId = identities.nextUserId();
                userIdByRef.put(ref, userId);
                report.count("identities new");
            } else if (linkedByEmail) {
                report.count("linked to an existing identity by email (no new identity)");
            } else if (firstTimeSeen) {
                report.count("identities already present (updated)");
            }
            boolean csa = Boolean.TRUE.equals(user.getIsSuperAdmin());

            NewCustomerIdentity identity = null;
            if (!linkedByEmail) {
                if (user.getPassportNationality() != null && !user.getPassportNationality().isBlank()
                        && UserMapping.passportNationalityId(user, nationalities) == null) {
                    report.count("passport nationality not in the nationality master (nationality left empty)");
                }
                identity = UserMapping.identity(user, ref, newHandle(), userId, nationalities);
                newIdentities.add(identity);
                if (email != null) {
                    emailToRef.putIfAbsent(email, ref);
                }
            }
            NewMembership membership = UserMapping.membership(cif, ref, userId, user, link, csa);
            newMemberships.add(membership);
            report.count("memberships " + membership.getState());
            if (csa) {
                report.count("csa memberships");
            }
            if (firstTimeSeen) {
                report.count("users migrated");
                report.count("identity status " + identity.getStatus());
                report.count("legacy user status '" + UserMapping.statusLabel(user.getStatus()) + "'");
                if (identity.getEmail() == null) {
                    report.count("users without email (stored empty)");
                }
                if (identity.getMobileE164() == null && user.getContactNo() != null && !user.getContactNo().isBlank()) {
                    report.count("mobile numbers not normalisable (stored empty)");
                }
            }
            report.count("legacy link status '" + UserMapping.statusLabel(link.getApplicationStatus()) + "'");

            if ("DELETED".equals(membership.getState())) {
                report.count("memberships DELETED: no entitlements written");
                continue;
            }
            newUserAppRoles.add(NewUserAppRole.builder()
                    .id(NewUserAppRole.derivedId(ref, cif)).userId(ref).cifId(cif)
                    .appRoleId(csa ? csaRoleId : migrationRoleId).build());
            for (NewModule module : liveModules) {
                newPermissionUnits.add(NewPermissionUnit.builder()
                        .id(NewPermissionUnit.derivedId(ref, cif, module.getId(), null))
                        .userId(ref).cif(cif).moduleId(module.getId())
                        .permission(MigrationRoleSettings.PERMISSION_ALL)
                        .hasAllAccountAccess("account".equalsIgnoreCase(module.getAccessType()))
                        .build());
            }
            if (csa) {
                LimitRows.build("user limit (CSA, copied from corporate)", UserMigrationSettings.LIMIT_ENTITY_USER,
                        ref.toString(), cif, corporateLimits, moduleMap, id -> true, newAppLimits, report);
            } else {
                LimitRows.build("user limit", UserMigrationSettings.LIMIT_ENTITY_USER, ref.toString(), cif,
                        limitsByUser.getOrDefault(user.getId(), List.of()), moduleMap, id -> true, newAppLimits, report);
            }
        }
        report.count("cifs processed");

        // In a dry run these calls export CSV rows instead of writing (see DestinationDb).
        StepTransactions.run(dryRun, identityTx, () -> {
            inBatches(newIdentities, identities::upsertAll);
            inBatches(newMemberships, memberships::upsertAll);
        });
        StepTransactions.run(dryRun, entitlementsTx, () -> {
            inBatches(newUserAppRoles, userAppRoles::upsertAll);
            inBatches(newPermissionUnits, permissionUnits::upsertAll);
            inBatches(newAppLimits, appLimits::upsertAll);
        });
    }

    /** One link per user: a user with several rows for the same customer keeps the live one, else the latest. */
    private static Map<UUID, LegacyUserCustomer> chooseLinks(List<LegacyUserCustomer> rows, UsersReport report) {
        Map<UUID, LegacyUserCustomer> best = new LinkedHashMap<>();
        for (LegacyUserCustomer row : rows) {
            if (row.getUserId() == null) {
                report.count("links without user_id (skipped)");
                continue;
            }
            LegacyUserCustomer current = best.get(row.getUserId());
            if (current == null) {
                best.put(row.getUserId(), row);
                continue;
            }
            report.count("duplicate links for one user and cif (one kept)");
            if (isBetter(row, current)) {
                best.put(row.getUserId(), row);
            }
        }
        return best;
    }

    private static boolean isBetter(LegacyUserCustomer candidate, LegacyUserCustomer current) {
        if (candidate.isDeleted() != current.isDeleted()) {
            return !candidate.isDeleted();
        }
        return candidate.getCreatedOn() != null
                && (current.getCreatedOn() == null || candidate.getCreatedOn().isAfter(current.getCreatedOn()));
    }

    private UUID findCsaRoleId() {
        List<UUID> ids = appRoles.findTemplateIdsByType(UserMigrationSettings.CSA_APP_ROLE_TYPE);
        if (ids.size() != 1) {
            throw new IllegalStateException("Expected exactly one default role in app_role with cif null and type '"
                    + UserMigrationSettings.CSA_APP_ROLE_TYPE + "', found " + ids.size()
                    + (ids.isEmpty() ? ". Run step 3 first, or fix CSA_APP_ROLE_TYPE in UserMigrationSettings." : "."));
        }
        return ids.get(0);
    }

    /** The migrationUserRole of every CIF (created by step 4); aborts, listing them, if any is missing. */
    private Map<String, UUID> findMigrationRoleIds(List<String> cifs) {
        Set<UUID> existing = appRoles.findAllIds();
        Map<String, UUID> byCif = new HashMap<>();
        List<String> missing = new ArrayList<>();
        for (String cif : cifs) {
            UUID id = NewAppRole.derivedId(cif, MigrationRoleSettings.ROLE_NAME);
            byCif.put(cif, id);
            if (!existing.contains(id)) {
                missing.add(cif);
            }
        }
        if (!missing.isEmpty()) {
            throw new IllegalStateException("No " + MigrationRoleSettings.ROLE_NAME + " in app_role for "
                    + missing.size() + " CIF(s), run step 4 for them first: "
                    + String.join(", ", missing.subList(0, Math.min(20, missing.size())))
                    + (missing.size() > 20 ? ", ..." : ""));
        }
        return byCif;
    }

    private static byte[] newHandle() {
        byte[] handle = new byte[HANDLE_BYTES];
        RANDOM.nextBytes(handle);
        return handle;
    }

    private static <T> void inBatches(List<T> rows, Consumer<List<T>> writer) {
        for (int from = 0; from < rows.size(); from += BATCH_SIZE) {
            writer.accept(rows.subList(from, Math.min(from + BATCH_SIZE, rows.size())));
        }
    }
}
