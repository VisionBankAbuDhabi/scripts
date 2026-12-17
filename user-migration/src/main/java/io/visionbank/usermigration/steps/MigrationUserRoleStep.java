package io.visionbank.usermigration.steps;

import io.visionbank.usermigration.destination.model.NewAppRole;
import io.visionbank.usermigration.destination.model.NewRoleModulePermission;
import io.visionbank.usermigration.destination.repository.NewAppRoleRepository;
import io.visionbank.usermigration.destination.repository.NewModuleRepository;
import io.visionbank.usermigration.destination.repository.NewRoleModulePermissionRepository;
import io.visionbank.usermigration.input.CifFileReader;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Step 4: for every CIF in a CSV/XLSX, create one admin role ({@link MigrationRoleSettings}) in the ENTITLEMENTS
 * DB's {@code app_role}, then give each of those roles permission 7 (view + initiate + approve) on every live
 * and active module in {@code role_module_permission}.
 * <p>
 * Usage: {@code --steps=4 --cifs-file=/path/cifs.csv} (single column {@code cif}). Needs step 1 (modules) done
 * and the template role in the DB. The ids are derived from (cif, role name) and (role, module), so the step is
 * rerunnable and a rerun also picks up modules added since. Roles and permissions are written in one transaction.
 * <p>
 * Not covered here: per-account access for account-based modules (a separate table, still to be decided).
 */
@Slf4j
@Component
public class MigrationUserRoleStep implements MigrationStep {

    private static final int BATCH_SIZE = 1000;

    private final NewAppRoleRepository roles;
    private final NewRoleModulePermissionRepository permissions;
    private final NewModuleRepository modules;
    private final PlatformTransactionManager transactionManager;
    private final io.visionbank.usermigration.source.repository.LegacyCustomerLookup customers;

    public MigrationUserRoleStep(io.visionbank.usermigration.source.repository.LegacyCustomerLookup customers,
                                 NewAppRoleRepository roles,
                                 NewRoleModulePermissionRepository permissions,
                                 NewModuleRepository modules,
                                 @Qualifier("entitlementsTransactionManager") PlatformTransactionManager transactionManager) {
        this.customers = customers;
        this.roles = roles;
        this.permissions = permissions;
        this.modules = modules;
        this.transactionManager = transactionManager;
    }

    @Override
    public int order() {
        return 4;
    }


    @Override
    public java.util.List<StepOption> options() {
        return java.util.List.of(new StepOption("cifs-file", "CIF list file (.csv/.xlsx, one column: cif). Optional: if missing or empty, ALL customers of the legacy CUS_CUSTOMER table are used", false, "cifs"));
    }

    @Override
    public String title() {
        return "Create " + MigrationRoleSettings.ROLE_NAME + " per CIF";
    }

    @Override
    public void run(StepContext context) {
        List<String> cifs = CifSource.load(context, customers);

        Set<UUID> existingRoleIds = roles.findAllIds();
        if (!existingRoleIds.contains(MigrationRoleSettings.TEMPLATE_ROLE_ID)) {
            throw new IllegalStateException("Template role " + MigrationRoleSettings.TEMPLATE_ROLE_ID
                    + " not found in app_role. Run step 3 first, or fix TEMPLATE_ROLE_ID in MigrationRoleSettings.");
        }
        List<UUID> moduleIds = modules.findLiveActiveIds();
        if (moduleIds.isEmpty()) {
            throw new IllegalStateException("No live and active modules found. Run step 1 first.");
        }

        List<NewAppRole> newRoles = new ArrayList<>();
        List<NewRoleModulePermission> newPermissions = new ArrayList<>();
        for (String cif : cifs) {
            NewAppRole role = NewAppRole.builder()
                    .id(NewAppRole.derivedId(cif, MigrationRoleSettings.ROLE_NAME))
                    .name(MigrationRoleSettings.ROLE_NAME)
                    .type(MigrationRoleSettings.ROLE_TYPE)
                    .cif(cif)
                    .templateRoleId(MigrationRoleSettings.TEMPLATE_ROLE_ID)
                    .status(MigrationRoleSettings.ROLE_STATUS)
                    .build();
            newRoles.add(role);
            for (UUID moduleId : moduleIds) {
                newPermissions.add(NewRoleModulePermission.builder()
                        .id(NewRoleModulePermission.derivedId(role.getId(), moduleId))
                        .roleId(role.getId())
                        .moduleId(moduleId)
                        .permission(MigrationRoleSettings.PERMISSION_ALL)
                        .build());
            }
        }

        long existing = newRoles.stream().filter(r -> existingRoleIds.contains(r.getId())).count();
        log.info("{} CIFs: {} roles to create, {} already exist (will be updated); "
                        + "{} live and active modules -> {} permission rows (permission {})",
                cifs.size(), newRoles.size() - existing, existing, moduleIds.size(),
                newPermissions.size(), MigrationRoleSettings.PERMISSION_ALL);

        StepTransactions.run(context.isDryRun(), transactionManager, () -> {
            inBatches(newRoles, roles::upsertAll);
            inBatches(newPermissions, permissions::upsertAll);
        });
        log.info(context.isDryRun() ? "[dry-run] {} roles and {} role permissions exported to CSV, nothing written"
                : "Upserted {} roles and {} role permissions", newRoles.size(), newPermissions.size());
    }

    private static <T> void inBatches(List<T> rows, Consumer<List<T>> writer) {
        for (int from = 0; from < rows.size(); from += BATCH_SIZE) {
            writer.accept(rows.subList(from, Math.min(from + BATCH_SIZE, rows.size())));
        }
    }
}
