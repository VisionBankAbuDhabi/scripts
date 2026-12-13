package io.visionbank.usermigration.steps;

import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Runs a step's writes in one transaction. In a dry run the writes still execute, but {@code DestinationDb} turns
 * them into CSV rows instead of database writes, so no transaction (and no connection) is needed.
 */
final class StepTransactions {

    private StepTransactions() {
    }

    static void run(boolean dryRun, PlatformTransactionManager manager, Runnable writes) {
        if (dryRun) {
            writes.run();
        } else {
            new TransactionTemplate(manager).executeWithoutResult(status -> writes.run());
        }
    }
}
