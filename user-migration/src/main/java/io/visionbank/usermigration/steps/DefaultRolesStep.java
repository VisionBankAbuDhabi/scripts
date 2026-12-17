package io.visionbank.usermigration.steps;

import io.visionbank.usermigration.destination.model.NewAppRole;
import io.visionbank.usermigration.destination.model.NewRoleModulePermission;
import io.visionbank.usermigration.destination.repository.NewAppRoleRepository;
import io.visionbank.usermigration.destination.repository.NewModuleRepository;
import io.visionbank.usermigration.destination.repository.NewRoleModulePermissionRepository;
import io.visionbank.usermigration.input.References;
import io.visionbank.usermigration.input.RoleFileReader;
import io.visionbank.usermigration.input.RolePermissionFileReader;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Step 3: populate default roles and their permissions in the ENTITLEMENTS DB, from CSV/XLSX files.
 * <ul>
 *   <li>Part 1: {@code --roles-file=roles.csv} -> {@code app_role}</li>
 *   <li>Part 2: {@code --role-permissions-file=perms.csv} -> {@code role_module_permission}</li>
 * </ul>
 * Give either or both. Both files are validated before anything is written (part 2 may reference roles from
 * part 1's file, or roles already in the DB; modules must already exist, run step 1 first). Everything is then
 * written in one transaction, roles first. Upsert on id, so reruns are safe. See source-of-truth/.
 */
@Slf4j
@Component
public class DefaultRolesStep implements MigrationStep {

    private final NewAppRoleRepository roles;
    private final NewRoleModulePermissionRepository permissions;
    private final NewModuleRepository modules;
    private final PlatformTransactionManager transactionManager;

    public DefaultRolesStep(NewAppRoleRepository roles,
                            NewRoleModulePermissionRepository permissions,
                            NewModuleRepository modules,
                            @Qualifier("entitlementsTransactionManager") PlatformTransactionManager transactionManager) {
        this.roles = roles;
        this.permissions = permissions;
        this.modules = modules;
        this.transactionManager = transactionManager;
    }

    @Override
    public int order() {
        return 3;
    }


    @Override
    public java.util.List<StepOption> options() {
        return java.util.List.of(new StepOption("roles-file", "Default roles file (.csv/.xlsx)", false, "roles"),
                new StepOption("role-permissions-file", "Role permissions file (.csv/.xlsx)", false, "role-permissions"));
    }

    @Override
    public String title() {
        return "Populate default roles and permissions";
    }

    @Override
    public void run(StepContext context) {
        Optional<Path> rolesFile = context.option("roles-file").map(Path::of);
        Optional<Path> permissionsFile = context.option("role-permissions-file").map(Path::of);
        if (rolesFile.isEmpty() && permissionsFile.isEmpty()) {
            throw new IllegalArgumentException("Step 3 needs --roles-file=<roles.csv|xlsx> and/or "
                    + "--role-permissions-file=<perms.csv|xlsx>");
        }

        List<NewAppRole> newRoles = rolesFile.map(RoleFileReader::read).orElse(List.of());
        Set<UUID> existingRoleIds = roles.findAllIds();
        Set<UUID> allRoleIds = new HashSet<>(existingRoleIds);
        newRoles.forEach(r -> allRoleIds.add(r.getId()));
        checkTemplateRoleRefs(newRoles, allRoleIds);

        List<NewRoleModulePermission> newPermissions = new ArrayList<>();
        Set<UUID> existingPermissionIds = Set.of();
        if (permissionsFile.isPresent()) {
            References refs = buildReferences(newRoles, allRoleIds);
            newPermissions = RolePermissionFileReader.read(permissionsFile.get(), refs);
            existingPermissionIds = permissions.findAllIds();
        }

        log.info("Roles: {} in file ({} new, {} already present)", newRoles.size(),
                newRoles.stream().filter(r -> !existingRoleIds.contains(r.getId())).count(),
                newRoles.stream().filter(r -> existingRoleIds.contains(r.getId())).count());
        Set<UUID> existingPerms = existingPermissionIds;
        log.info("Role permissions: {} in file ({} new, {} already present)", newPermissions.size(),
                newPermissions.stream().filter(p -> !existingPerms.contains(p.getId())).count(),
                newPermissions.stream().filter(p -> existingPerms.contains(p.getId())).count());

        List<NewRoleModulePermission> toWrite = newPermissions;
        StepTransactions.run(context.isDryRun(), transactionManager, () -> {
            if (!newRoles.isEmpty()) {
                roles.upsertAll(newRoles);
            }
            if (!toWrite.isEmpty()) {
                permissions.upsertAll(toWrite);
            }
        });
        log.info(context.isDryRun() ? "[dry-run] {} roles and {} role permissions exported to CSV, nothing written"
                : "Upserted {} roles and {} role permissions", newRoles.size(), newPermissions.size());
    }

    private References buildReferences(List<NewAppRole> newRoles, Set<UUID> allRoleIds) {
        Map<String, Set<UUID>> templateByName = new HashMap<>(roles.findTemplateIdsByName());
        for (NewAppRole r : newRoles) {
            if (r.isTemplate()) {
                templateByName.computeIfAbsent(r.getName().toLowerCase(Locale.ROOT), k -> new HashSet<>()).add(r.getId());
            }
        }
        Map<String, UUID> bySlug = modules.findIdsBySlug();
        return new References(allRoleIds, templateByName, new HashSet<>(modules.findAllIds()), bySlug);
    }

    private static void checkTemplateRoleRefs(List<NewAppRole> newRoles, Set<UUID> allRoleIds) {
        List<String> errors = new ArrayList<>();
        for (NewAppRole r : newRoles) {
            if (r.getTemplateRoleId() != null && !allRoleIds.contains(r.getTemplateRoleId())) {
                errors.add("role '" + r.getName() + "': template_role_id " + r.getTemplateRoleId()
                        + " not found (not in the DB nor in the roles file)");
            }
        }
        if (!errors.isEmpty()) {
            throw new IllegalArgumentException("Roles file is invalid, nothing was written:\n - "
                    + String.join("\n - ", errors));
        }
    }
}
