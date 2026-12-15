package io.visionbank.usermigration.steps;

import org.springframework.stereotype.Component;

/** Step 6: Map auth-matrix. See MIGRATION_CHECKLIST.md. */
@Component
public class AuthMatrixStep implements MigrationStep {

    @Override
    public int order() {
        return 6;
    }

    @Override
    public boolean implemented() {
        return false;
    }

    @Override
    public String title() {
        return "Map auth-matrix";
    }

    @Override
    public void run(StepContext context) {
        // TODO: map approval rules/levels
        throw new UnsupportedOperationException("Step 6 (Map auth-matrix) is not implemented yet");
    }
}
