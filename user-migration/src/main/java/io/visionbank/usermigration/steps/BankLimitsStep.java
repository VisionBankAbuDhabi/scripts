package io.visionbank.usermigration.steps;

import io.visionbank.usermigration.destination.model.NewAppLimit;
import io.visionbank.usermigration.destination.repository.NewAppLimitRepository;
import io.visionbank.usermigration.destination.repository.NewModuleRepository;
import io.visionbank.usermigration.source.repository.LegacyEntityLimitRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Step 2: bank-wide limits, right after the modules. Reads ENT_GLOBAL_LIMIT (module id is in the row) and writes
 * {@code app_limits} rows with entity_type {@code bank} and entity_id {@code bank}, each legacy row as a daily_total
 * and a per_transaction row. Only for the modules in {@link UserMigrationSettings#BANK_LIMIT_MODULE_SLUGS}; limits
 * on other modules are ignored. Usage: {@code --steps=2 --module-map-file=/path/module-map.xlsx}. Needs step 1 done.
 */
@Slf4j
@Component
public class BankLimitsStep implements MigrationStep {

    private final LegacyEntityLimitRepository legacyLimits;
    private final NewAppLimitRepository appLimits;
    private final NewModuleRepository modules;
    private final PlatformTransactionManager transactionManager;

    public BankLimitsStep(LegacyEntityLimitRepository legacyLimits,
                          NewAppLimitRepository appLimits,
                          NewModuleRepository modules,
                          @Qualifier("entitlementsTransactionManager") PlatformTransactionManager transactionManager) {
        this.legacyLimits = legacyLimits;
        this.appLimits = appLimits;
        this.modules = modules;
        this.transactionManager = transactionManager;
    }

    @Override
    public int order() {
        return 2;
    }


    @Override
    public java.util.List<StepOption> options() {
        return java.util.List.of(new StepOption("module-map-file", "Module map file (.csv/.xlsx: new module id + Legacy DB module slug)", true, "module-map"));
    }

    @Override
    public String title() {
        return "Bank limits";
    }

    @Override
    public void run(StepContext context) {
        Map<String, UUID> moduleMap = ModuleMaps.load(context, order(), modules);

        Map<String, UUID> idsBySlug = modules.findIdsBySlug();
        Set<UUID> bankModules = new HashSet<>();
        List<String> missing = new ArrayList<>();
        for (String slug : UserMigrationSettings.BANK_LIMIT_MODULE_SLUGS) {
            UUID id = idsBySlug.get(slug);
            if (id == null) {
                missing.add(slug);
            } else {
                bankModules.add(id);
            }
        }
        if (!missing.isEmpty()) {
            throw new IllegalStateException("Bank-limit modules not found in the entitlements DB (run step 1 first): "
                    + String.join(", ", missing));
        }

        UsersReport report = new UsersReport("Step 2 (bank limits) summary");
        List<NewAppLimit> rows = new ArrayList<>();
        LimitRows.build("bank limit", UserMigrationSettings.LIMIT_ENTITY_BANK, UserMigrationSettings.BANK_ENTITY_ID,
                null, legacyLimits.findBankLimits(), moduleMap, bankModules::contains, rows, report);
        report.log(log);

        StepTransactions.run(context.isDryRun(), transactionManager, () -> {
            for (int from = 0; from < rows.size(); from += 1000) {
                appLimits.upsertAll(rows.subList(from, Math.min(from + 1000, rows.size())));
            }
        });
        log.info(context.isDryRun() ? "[dry-run] {} bank limit rows exported to CSV, nothing written"
                : "Upserted {} bank limit rows", rows.size());
    }
}
