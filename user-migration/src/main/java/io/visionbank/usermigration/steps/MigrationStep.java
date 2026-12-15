package io.visionbank.usermigration.steps;

/**
 * One chronological phase of the migration. Steps run in {@link #order()} order, one at a time,
 * and are selected from the command line (--steps=all or --steps=1,3). Each must be idempotent
 * (upsert on a natural key) so a rerun never duplicates data.
 */
public interface MigrationStep {

    /** Position in the chronology (1-based); also the number used with --steps. */
    int order();

    String title();

    void run(StepContext context);

    /** The command-line options this step reads, so the menu can ask for them. */
    default java.util.List<StepOption> options() {
        return java.util.List.of();
    }

    /** False for steps that are only placeholders; they are skipped. */
    default boolean implemented() {
        return true;
    }
}
