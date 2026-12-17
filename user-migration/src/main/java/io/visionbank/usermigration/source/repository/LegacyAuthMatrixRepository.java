package io.visionbank.usermigration.source.repository;

import io.visionbank.usermigration.db.SourceDb;
import io.visionbank.usermigration.source.model.LegacyAuthApprover;
import io.visionbank.usermigration.source.model.LegacyAuthScenario;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * SELECT-only: the legacy authority matrix of one customer (CUS_CUSTOMER.id): its scenarios (amount bands, per module)
 * and the approvers of each. This is the legacy approvers query without the amount filter. A scenario with no
 * approvers is valid (single signature), so scenarios and approvers are read separately. Soft-deleted rows are ignored.
 */
@Component
public class LegacyAuthMatrixRepository {

    private static final String CUSTOMER_SCENARIOS =
            "SELECT s.id FROM ENT_AUTHORITY_MATRIX_SCENARIO s WHERE s.customer_id = CAST(? AS uniqueidentifier) "
                    + "AND s.deleted_on IS NULL";

    private final SourceDb db;

    public LegacyAuthMatrixRepository(SourceDb db) {
        this.db = db;
    }

    public List<LegacyAuthScenario> findScenarios(UUID customerId) {
        return db.query("SELECT s.id AS id, m.slug AS module_slug, s.min_limit AS min_limit, s.max_limit AS max_limit, "
                        + "s.auth_hierarchy AS auth_hierarchy "
                        + "FROM ENT_AUTHORITY_MATRIX_SCENARIO s LEFT JOIN ENT_MODULE m ON m.id = s.module_id "
                        + "WHERE s.customer_id = CAST(? AS uniqueidentifier) AND s.deleted_on IS NULL",
                LegacyAuthScenario.ROW_MAPPER, customerId.toString());
    }

    public List<LegacyAuthApprover> findApprovers(UUID customerId) {
        String id = customerId.toString();
        return db.query("SELECT sc.authority_matrix_scenario_id AS scenario_id, 'ANY' AS authority_type, "
                        + "sc.level AS level, sc.customer_id AS entity_id "
                        + "FROM ENT_AUTHORITY_MATRIX_SCENARIO_CUSTOMER sc "
                        + "WHERE sc.deleted_on IS NULL AND sc.authority_matrix_scenario_id IN (" + CUSTOMER_SCENARIOS + ") "
                        + "UNION ALL "
                        + "SELECT sg.authority_matrix_scenario_id, 'ROLE', sg.level, sg.role_id "
                        + "FROM ENT_AUTHORITY_MATRIX_SCENARIO_GROUP sg "
                        + "WHERE sg.deleted_on IS NULL AND sg.authority_matrix_scenario_id IN (" + CUSTOMER_SCENARIOS + ") "
                        + "UNION ALL "
                        + "SELECT su.authority_matrix_scenario_id, 'USER', su.level, su.user_id "
                        + "FROM ENT_AUTHORITY_MATRIX_SCENARIO_USER su "
                        + "WHERE su.deleted_on IS NULL AND su.authority_matrix_scenario_id IN (" + CUSTOMER_SCENARIOS + ") "
                        + "ORDER BY level",
                LegacyAuthApprover.ROW_MAPPER, id, id, id);
    }
}
