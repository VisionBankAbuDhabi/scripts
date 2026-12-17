package io.visionbank.usermigration.steps;

import io.visionbank.usermigration.destination.model.NewModule;
import io.visionbank.usermigration.destination.repository.NewModuleRepository;
import io.visionbank.usermigration.input.ModuleFileReader;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Step 1: populate the new ENTITLEMENTS DB's modules from a CSV/XLSX shaped like the Module entity.
 * Usage: {@code --steps=1 --modules-file=/path/modules.csv}. The file is fully validated before anything is
 * written, and all rows are written in one transaction (all or nothing). Upsert on id, so reruns are safe.
 * See source-of-truth/modules-template.csv.
 */
@Slf4j
@Component
public class ModulesStep implements MigrationStep {

    private final NewModuleRepository modules;
    private final PlatformTransactionManager transactionManager;

    public ModulesStep(NewModuleRepository modules,
                       @Qualifier("entitlementsTransactionManager") PlatformTransactionManager transactionManager) {
        this.modules = modules;
        this.transactionManager = transactionManager;
    }

    @Override
    public int order() {
        return 1;
    }


    @Override
    public java.util.List<StepOption> options() {
        return java.util.List.of(new StepOption("modules-file", "Modules file (.csv/.xlsx, Module entity columns)", true, "modules"));
    }

    @Override
    public String title() {
        return "Populate modules (VB 2.0)";
    }

    @Override
    public void run(StepContext context) {
        Path file = context.option("modules-file").map(Path::of).orElseThrow(() -> new IllegalArgumentException(
                "Step 1 needs --modules-file=/path/to/modules.csv (or .xlsx)"));

        List<NewModule> parsed = ModuleFileReader.read(file);
        Set<UUID> existing = modules.findAllIds();
        long updates = parsed.stream().filter(m -> existing.contains(m.getId())).count();
        log.info("Read {} modules from {}: {} new, {} already present (will be updated)",
                parsed.size(), file, parsed.size() - updates, updates);

        StepTransactions.run(context.isDryRun(), transactionManager, () -> modules.upsertAll(parsed));
        log.info(context.isDryRun() ? "[dry-run] {} modules exported to CSV, nothing written" : "Upserted {} modules",
                parsed.size());
    }
}
