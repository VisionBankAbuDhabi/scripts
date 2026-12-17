package io.visionbank.usermigration.steps;

import io.visionbank.usermigration.destination.model.NewAppRole;
import io.visionbank.usermigration.destination.model.NewAuthorityMatrix;
import io.visionbank.usermigration.destination.model.NewAuthorityMatrixScenario;
import io.visionbank.usermigration.destination.model.NewAuthorityMatrixScenarioGroup;
import io.visionbank.usermigration.destination.repository.NewAppRoleRepository;
import io.visionbank.usermigration.destination.repository.NewAuthorityMatrixRepository;
import io.visionbank.usermigration.destination.repository.NewCustomerIdentityRepository;
import io.visionbank.usermigration.destination.repository.NewModuleRepository;
import io.visionbank.usermigration.input.CifFileReader;
import io.visionbank.usermigration.source.model.LegacyAuthApprover;
import io.visionbank.usermigration.source.model.LegacyAuthScenario;
import io.visionbank.usermigration.source.repository.LegacyAuthMatrixRepository;
import io.visionbank.usermigration.source.repository.LegacyCustomerLookup;
import io.visionbank.usermigration.source.repository.LegacyUserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Step 6: the authority matrix (approval chains per amount band), for the modules that have
 * {@code is_authority_matrix_enabled} and a legacy module in the module map.
 * <p>
 * Per CIF and module, every legacy scenario (ENT_AUTHORITY_MATRIX_SCENARIO) becomes an {@code authority_matrix_scenario}
 * under one {@code authority_matrix} (cif, module). Its approvers become {@code authority_matrix_scenario_group} rows,
 * one per (level, type): ANY -> {@code any} (no ids); USER -> {@code users} with each user's new customer_ref (the
 * identity they were migrated to, also when linked by email); ROLE -> {@code roles} with the CIF's migrationUserRole.
 * Levels and the hierarchy (SEQUENTIAL/PARALLEL) are copied; total_approval_levels = required_approvals = the number
 * of levels that have approvers; currency USD. Scenarios without both limits, with a min above the max, or overlapping
 * an earlier band are skipped and counted (the new table forbids overlapping bands).
 * <p>
 * Usage: {@code --steps=6 --cifs-file=... --module-map-file=...}. Needs steps 1, 3, 4 and 5 done (in a dry run, in the
 * same run).
 */
@Slf4j
@Component
public class AuthMatrixStep implements MigrationStep {

    private static final int BATCH_SIZE = 1000;

    private final LegacyCustomerLookup customers;
    private final LegacyAuthMatrixRepository legacyMatrix;
    private final LegacyUserRepository users;
    private final NewModuleRepository modules;
    private final NewAppRoleRepository appRoles;
    private final NewCustomerIdentityRepository identities;
    private final NewAuthorityMatrixRepository matrices;
    private final PlatformTransactionManager entitlementsTx;

    public AuthMatrixStep(LegacyCustomerLookup customers,
                          LegacyAuthMatrixRepository legacyMatrix,
                          LegacyUserRepository users,
                          NewModuleRepository modules,
                          NewAppRoleRepository appRoles,
                          NewCustomerIdentityRepository identities,
                          NewAuthorityMatrixRepository matrices,
                          @Qualifier("entitlementsTransactionManager") PlatformTransactionManager entitlementsTx) {
        this.customers = customers;
        this.legacyMatrix = legacyMatrix;
        this.users = users;
        this.modules = modules;
        this.appRoles = appRoles;
        this.identities = identities;
        this.matrices = matrices;
        this.entitlementsTx = entitlementsTx;
    }

    @Override
    public int order() {
        return 6;
    }

    @Override
    public String title() {
        return "Map auth-matrix";
    }

    @Override
    public java.util.List<StepOption> options() {
        return java.util.List.of(
                new StepOption("cifs-file", "CIF list file (.csv/.xlsx, one column: cif)", true, "cifs"),
                new StepOption("module-map-file", "Module map file (.csv/.xlsx: new module id + Legacy DB module slug)", true, "module-map"));
    }

    @Override
    public void run(StepContext context) {
        Path file = context.option("cifs-file").map(Path::of).orElseThrow(() -> new IllegalArgumentException(
                "Step 6 needs --cifs-file=/path/to/cifs.csv (or .xlsx) with a single column 'cif'"));
        List<String> cifs = CifFileReader.read(file);
        Map<String, UUID> moduleMap = ModuleMaps.load(context, order(), modules);

        // Only modules with the authority matrix on, and only those that have a legacy module to read from.
        Set<UUID> enabled = modules.findAuthorityMatrixEnabledIds();
        Map<String, UUID> legacySlugToModule = new HashMap<>();
        moduleMap.forEach((slug, id) -> {
            if (enabled.contains(id)) {
                legacySlugToModule.put(slug, id);
            }
        });
        log.info("{} modules have the authority matrix on, {} of them map to a legacy module",
                enabled.size(), legacySlugToModule.size());
        if (legacySlugToModule.isEmpty()) {
            throw new IllegalStateException("No module with is_authority_matrix_enabled maps to a legacy module in the "
                    + "module map; nothing to migrate. Check step 1 (modules) and the module map.");
        }

        Map<String, UUID> roleIdByCif = migrationRoleIds(cifs);
        Map<UUID, String> userIdByRef = identities.findUserIdsByCustomerRef();
        Map<String, UUID> emailToRef = MigratedIdentities.emailIndex(identities, users);

        UsersReport report = new UsersReport("Step 6 (auth matrix) summary");
        for (String cif : cifs) {
            report.count("cifs in file");
            processCif(cif, roleIdByCif.get(cif), legacySlugToModule, userIdByRef, emailToRef, report, context.isDryRun());
        }
        report.log(log);
        if (context.isDryRun()) {
            log.info("[dry-run] nothing was written to the databases; the rows are in the CSV files");
        }
    }

    private void processCif(String cif, UUID roleId, Map<String, UUID> legacySlugToModule, Map<UUID, String> userIdByRef,
                            Map<String, UUID> emailToRef, UsersReport report, boolean dryRun) {
        List<UUID> customerIds = customers.findIdsByCif(cif);
        if (customerIds.size() != 1) {
            report.count(customerIds.isEmpty() ? "cifs unknown in legacy (skipped)" : "cifs duplicated in legacy (skipped)");
            report.problem("cif " + cif + ": " + (customerIds.isEmpty() ? "no CUS_CUSTOMER with this rim_no"
                    : customerIds.size() + " CUS_CUSTOMER rows with this rim_no"));
            return;
        }
        UUID customerId = customerIds.get(0);
        List<LegacyAuthScenario> scenarios = legacyMatrix.findScenarios(customerId);
        if (scenarios.isEmpty()) {
            report.count("cifs without an authority matrix");
            return;
        }
        Map<UUID, List<LegacyAuthApprover>> approversByScenario = legacyMatrix.findApprovers(customerId).stream()
                .collect(Collectors.groupingBy(LegacyAuthApprover::getScenarioId));
        Map<UUID, UUID> userRefs = resolveUsers(approversByScenario, userIdByRef, emailToRef);

        // Scenarios by new module, keeping only valid bands.
        Map<UUID, List<LegacyAuthScenario>> byModule = new TreeMap<>();
        for (LegacyAuthScenario s : scenarios) {
            report.count("legacy scenarios");
            UUID moduleId = s.getModuleSlug() == null ? null : legacySlugToModule.get(s.getModuleSlug().toLowerCase(Locale.ROOT));
            if (moduleId == null) {
                report.count("scenarios skipped: module has no authority matrix in the new system");
            } else if (s.getMinLimit() == null && s.getMaxLimit() == null) {
                report.count("scenarios skipped: min and max not set");
            } else if (s.getMinLimit() == null) {
                report.count("scenarios skipped: min limit not set");
            } else if (s.getMaxLimit() != null && s.getMinLimit().compareTo(s.getMaxLimit()) > 0) {
                report.count("scenarios skipped: min above max");
                report.problem("cif " + cif + ": legacy scenario " + s.getId() + " has min above max");
            } else {
                byModule.computeIfAbsent(moduleId, k -> new ArrayList<>()).add(s);
            }
        }

        List<NewAuthorityMatrix> newMatrices = new ArrayList<>();
        List<NewAuthorityMatrixScenario> newScenarios = new ArrayList<>();
        List<NewAuthorityMatrixScenarioGroup> newGroups = new ArrayList<>();
        for (Map.Entry<UUID, List<LegacyAuthScenario>> e : byModule.entrySet()) {
            UUID matrixId = NewAuthorityMatrix.derivedId(cif, e.getKey());
            List<LegacyAuthScenario> bands = nonOverlapping(cif, e.getValue(), report);
            if (bands.isEmpty()) {
                continue;
            }
            newMatrices.add(NewAuthorityMatrix.builder().id(matrixId).moduleId(e.getKey()).cif(cif).build());
            report.count("matrices (cif and module)");
            for (LegacyAuthScenario s : bands) {
                addScenario(cif, matrixId, s, approversByScenario.getOrDefault(s.getId(), List.of()), roleId, userRefs,
                        newScenarios, newGroups, report);
            }
        }
        if (newMatrices.isEmpty()) {
            return;
        }
        StepTransactions.run(dryRun, entitlementsTx, () -> {
            inBatches(newMatrices, matrices::upsertMatrices);
            inBatches(newScenarios, matrices::upsertScenarios);
            inBatches(newGroups, matrices::upsertGroups);
        });
    }

    private void addScenario(String cif, UUID matrixId, LegacyAuthScenario s, List<LegacyAuthApprover> approvers, UUID roleId,
                             Map<UUID, UUID> userRefs, List<NewAuthorityMatrixScenario> scenarios,
                             List<NewAuthorityMatrixScenarioGroup> groups, UsersReport report) {
        UUID scenarioId = NewAuthorityMatrixScenario.derivedId(s.getId());
        String hierarchy = hierarchy(s.getAuthHierarchy());
        if (hierarchy == null) {
            report.count("hierarchy not SEQUENTIAL or PARALLEL (left empty)");
        }
        Set<Long> levels = approvers.stream().map(LegacyAuthApprover::getLevel).collect(Collectors.toCollection(java.util.TreeSet::new));
        if (levels.stream().anyMatch(l -> l < 0 || l > Short.MAX_VALUE)) {
            report.count("scenarios skipped: approval level out of range");
            report.problem("cif " + cif + ": legacy scenario " + s.getId() + " has an approval level out of range");
            return;
        }
        short total = (short) levels.size();
        scenarios.add(NewAuthorityMatrixScenario.builder()
                .id(scenarioId).authorityMatrixId(matrixId)
                .minLimit(s.getMinLimit()).maxLimit(s.getMaxLimit())
                .limitCurrency(UserMigrationSettings.LIMIT_CURRENCY)
                .approvalHierarchyType(hierarchy)
                .requiredApprovals(total).totalApprovalLevels(total)
                .build());
        report.count("scenarios");
        if (approvers.isEmpty()) {
            report.count("scenarios without approvers (single signature)");
        }

        // One group row per (level, type); ids of the same level and type go into one array.
        Map<String, LinkedHashSet<UUID>> ids = new TreeMap<>();
        Set<String> anyKeys = new LinkedHashSet<>();
        for (LegacyAuthApprover a : approvers) {
            String key = String.format("%05d|%s", a.getLevel(), a.getAuthorityType());
            switch (a.getAuthorityType()) {
                case "ANY" -> anyKeys.add(key);
                case "ROLE" -> ids.computeIfAbsent(key, k -> new LinkedHashSet<>()).add(roleId);
                case "USER" -> {
                    UUID ref = userRefs.get(a.getEntityId());
                    if (ref == null) {
                        report.count("approver users not migrated (left out)");
                        ids.computeIfAbsent(key, k -> new LinkedHashSet<>());
                    } else {
                        ids.computeIfAbsent(key, k -> new LinkedHashSet<>()).add(ref);
                    }
                }
                default -> report.count("approvers of unknown type (ignored)");
            }
        }
        for (String key : anyKeys) {
            short level = Short.parseShort(key.substring(0, 5));
            groups.add(group(scenarioId, level, "any", null));
            report.count("approver groups: any");
        }
        ids.forEach((key, set) -> {
            short level = Short.parseShort(key.substring(0, 5));
            boolean user = key.endsWith("|USER");
            if (set.isEmpty()) {
                report.count("approver groups skipped: no migrated user at the level");
                return;
            }
            groups.add(group(scenarioId, level, user ? "users" : "roles", new ArrayList<>(set)));
            report.count(user ? "approver groups: users" : "approver groups: roles");
        });
    }

    private static NewAuthorityMatrixScenarioGroup group(UUID scenarioId, short level, String type, List<UUID> ids) {
        return NewAuthorityMatrixScenarioGroup.builder()
                .id(NewAuthorityMatrixScenarioGroup.derivedId(scenarioId, level, type))
                .authorityMatrixScenarioId(scenarioId).groupType(type).groupIds(ids).approvalLevel(level)
                .build();
    }

    /** Bands sorted by min; a band overlapping an earlier one (bounds are inclusive) is skipped. */
    private static List<LegacyAuthScenario> nonOverlapping(String cif, List<LegacyAuthScenario> bands, UsersReport report) {
        List<LegacyAuthScenario> sorted = new ArrayList<>(bands);
        sorted.sort(Comparator.comparing(LegacyAuthScenario::getMinLimit)
                .thenComparing(s -> s.getMaxLimit() == null ? BigDecimal.valueOf(Long.MAX_VALUE) : s.getMaxLimit())
                .thenComparing(s -> s.getId().toString()));
        List<LegacyAuthScenario> out = new ArrayList<>();
        BigDecimal previousMax = null;
        boolean previousOpen = false;
        for (LegacyAuthScenario s : sorted) {
            if (!out.isEmpty() && (previousOpen || s.getMinLimit().compareTo(previousMax) <= 0)) {
                report.count("scenarios skipped: overlaps an earlier band");
                report.problem("cif " + cif + ": legacy scenario " + s.getId() + " overlaps an earlier band of the same module");
                continue;
            }
            out.add(s);
            previousOpen = s.getMaxLimit() == null;
            previousMax = s.getMaxLimit();
        }
        return out;
    }

    private static String hierarchy(String legacy) {
        if (legacy == null) {
            return null;
        }
        String v = legacy.trim().toUpperCase(Locale.ROOT);
        return v.equals("SEQUENTIAL") ? "sequential" : v.equals("PARALLEL") ? "parallel" : null;
    }

    /**
     * Legacy user id -> the customer_ref of the identity that user was migrated to: their own id when they have an
     * identity, else the identity they were linked to by email. Users with neither are absent.
     */
    private Map<UUID, UUID> resolveUsers(Map<UUID, List<LegacyAuthApprover>> approversByScenario, Map<UUID, String> userIdByRef,
                                         Map<String, UUID> emailToRef) {
        Set<UUID> legacyUsers = approversByScenario.values().stream().flatMap(List::stream)
                .filter(a -> "USER".equals(a.getAuthorityType())).map(LegacyAuthApprover::getEntityId)
                .collect(Collectors.toSet());
        Map<UUID, UUID> out = new HashMap<>();
        Set<UUID> needEmail = new HashSet<>();
        for (UUID id : legacyUsers) {
            if (userIdByRef.containsKey(id)) {
                out.put(id, id);
            } else {
                needEmail.add(id);
            }
        }
        if (!needEmail.isEmpty()) {
            users.findEmailsByIds(needEmail).forEach((id, email) -> {
                String e = email == null || email.isBlank() ? null : email.trim().toLowerCase(Locale.ROOT);
                UUID ref = e == null ? null : emailToRef.get(e);
                if (ref != null) {
                    out.put(id, ref);
                }
            });
        }
        return out;
    }

    /** The migrationUserRole of every CIF (created by step 4); aborts, listing them, if any is missing. */
    private Map<String, UUID> migrationRoleIds(List<String> cifs) {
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
            throw new IllegalStateException("No " + MigrationRoleSettings.ROLE_NAME + " in app_role for " + missing.size()
                    + " CIF(s), run step 4 for them first: " + String.join(", ", missing.subList(0, Math.min(20, missing.size())))
                    + (missing.size() > 20 ? ", ..." : ""));
        }
        return byCif;
    }

    private static <T> void inBatches(List<T> rows, java.util.function.Consumer<List<T>> writer) {
        for (int from = 0; from < rows.size(); from += BATCH_SIZE) {
            writer.accept(rows.subList(from, Math.min(from + BATCH_SIZE, rows.size())));
        }
    }
}
