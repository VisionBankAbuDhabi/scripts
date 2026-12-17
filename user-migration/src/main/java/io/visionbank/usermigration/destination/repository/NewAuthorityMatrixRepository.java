package io.visionbank.usermigration.destination.repository;

import io.visionbank.usermigration.db.DestinationDb;
import io.visionbank.usermigration.destination.model.NewAuthorityMatrix;
import io.visionbank.usermigration.destination.model.NewAuthorityMatrixScenario;
import io.visionbank.usermigration.destination.model.NewAuthorityMatrixScenarioGroup;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Writes the three authority-matrix tables of the ENTITLEMENTS DB ({@code authority_matrix},
 * {@code authority_matrix_scenario}, {@code authority_matrix_scenario_group}; override with
 * {@code migration.authority-matrix.table}, {@code ...scenario.table}, {@code ...scenario-group.table}).
 * Upsert on id, INSERT/UPDATE only, through {@link DestinationDb}.
 */
@Component
public class NewAuthorityMatrixRepository {

    private final DestinationDb db;
    private final String matrixTable;
    private final String scenarioTable;
    private final String groupTable;

    public NewAuthorityMatrixRepository(
            @Qualifier("entitlementsDb") DestinationDb db,
            @Value("${migration.authority-matrix.table:authority_matrix}") String matrixTable,
            @Value("${migration.authority-matrix-scenario.table:authority_matrix_scenario}") String scenarioTable,
            @Value("${migration.authority-matrix-scenario-group.table:authority_matrix_scenario_group}") String groupTable) {
        this.db = db;
        this.matrixTable = BaseColumns.requireTable(matrixTable);
        this.scenarioTable = BaseColumns.requireTable(scenarioTable);
        this.groupTable = BaseColumns.requireTable(groupTable);
    }

    public void upsertMatrices(List<NewAuthorityMatrix> rows) {
        String sql = "INSERT INTO " + matrixTable + " (id, module_id, cif, " + BaseColumns.COLUMNS + ") "
                + "VALUES (?, ?, ?, " + BaseColumns.PLACEHOLDERS + ") "
                + "ON CONFLICT (id) DO UPDATE SET module_id = EXCLUDED.module_id, cif = EXCLUDED.cif, "
                + BaseColumns.ON_CONFLICT_SET;
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        db.batchUpdate(sql, rows.stream().map(r -> BaseColumns.concat(
                new Object[]{r.getId(), r.getModuleId(), r.getCif()}, BaseColumns.args(r, now))).toList());
    }

    public void upsertScenarios(List<NewAuthorityMatrixScenario> rows) {
        String sql = "INSERT INTO " + scenarioTable + " (id, authority_matrix_id, min_limit, max_limit, limit_currency, "
                + "approval_hierarchy_type, required_approvals, total_approval_levels, " + BaseColumns.COLUMNS + ") "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, " + BaseColumns.PLACEHOLDERS + ") "
                + "ON CONFLICT (id) DO UPDATE SET authority_matrix_id = EXCLUDED.authority_matrix_id, "
                + "min_limit = EXCLUDED.min_limit, max_limit = EXCLUDED.max_limit, "
                + "limit_currency = EXCLUDED.limit_currency, approval_hierarchy_type = EXCLUDED.approval_hierarchy_type, "
                + "required_approvals = EXCLUDED.required_approvals, "
                + "total_approval_levels = EXCLUDED.total_approval_levels, " + BaseColumns.ON_CONFLICT_SET;
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        db.batchUpdate(sql, rows.stream().map(r -> BaseColumns.concat(
                new Object[]{r.getId(), r.getAuthorityMatrixId(), r.getMinLimit(), r.getMaxLimit(), r.getLimitCurrency(),
                        r.getApprovalHierarchyType(), r.getRequiredApprovals(), r.getTotalApprovalLevels()},
                BaseColumns.args(r, now))).toList());
    }

    public void upsertGroups(List<NewAuthorityMatrixScenarioGroup> rows) {
        String sql = "INSERT INTO " + groupTable + " (id, authority_matrix_scenario_id, group_type, group_ids, "
                + "approval_level, " + BaseColumns.COLUMNS + ") "
                + "VALUES (?, ?, ?, CAST(? AS uuid[]), ?, " + BaseColumns.PLACEHOLDERS + ") "
                + "ON CONFLICT (id) DO UPDATE SET authority_matrix_scenario_id = EXCLUDED.authority_matrix_scenario_id, "
                + "group_type = EXCLUDED.group_type, group_ids = EXCLUDED.group_ids, "
                + "approval_level = EXCLUDED.approval_level, " + BaseColumns.ON_CONFLICT_SET;
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        db.batchUpdate(sql, rows.stream().map(r -> BaseColumns.concat(
                new Object[]{r.getId(), r.getAuthorityMatrixScenarioId(), r.getGroupType(), uuidArray(r.getGroupIds()),
                        r.getApprovalLevel()},
                BaseColumns.args(r, now))).toList());
    }

    /** A Postgres array literal ({a,b}) for CAST(? AS uuid[]); null stays null. */
    private static String uuidArray(List<UUID> ids) {
        return ids == null ? null : ids.stream().map(UUID::toString).collect(Collectors.joining(",", "{", "}"));
    }
}
