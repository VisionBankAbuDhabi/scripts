package io.visionbank.usermigration.steps;

import io.visionbank.usermigration.destination.model.NewAppLimit;
import io.visionbank.usermigration.mapping.LimitMapping;
import io.visionbank.usermigration.source.model.LegacyLimitRow;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Turns legacy limit rows (user, corporate or bank) into app_limits rows. One legacy row is one module's limits; if a
 * module has several, the latest wins. Rows without a resolvable module, with a module missing from the module map,
 * or with a daily count that does not fit an int, are skipped and counted. Rows for modules the caller does not
 * accept are ignored and counted separately.
 */
final class LimitRows {

    private LimitRows() {
    }

    /**
     * @param label  used in the report, e.g. "user limit"
     * @param cif    null for bank limits
     * @param accept which new modules this kind of limit is set for
     */
    static void build(String label, String entityType, String entityId, String cif,
                      List<? extends LegacyLimitRow> rows, Map<String, UUID> moduleMap, Predicate<UUID> accept,
                      List<NewAppLimit> out, UsersReport report) {
        Map<UUID, LegacyLimitRow> latestByModule = new LinkedHashMap<>();
        for (LegacyLimitRow l : rows) {
            if (l.getModuleSlug() == null || l.getModuleSlug().isBlank()) {
                report.count(label + " rows without a resolvable legacy module (skipped)");
                report.problem(label + " " + l.getDetailId() + " (" + where(cif) + ") has no module");
                continue;
            }
            UUID moduleId = moduleMap.get(l.getModuleSlug().trim().toLowerCase(Locale.ROOT));
            if (moduleId == null) {
                report.count(label + " rows for legacy module '" + l.getModuleSlug().trim()
                        + "' not in the module map (skipped)");
                continue;
            }
            if (!accept.test(moduleId)) {
                report.count(label + " rows for modules not in scope (ignored)");
                continue;
            }
            if (!LimitMapping.countFits(l.getMaxAllowedTransactions())) {
                report.count(label + " rows with max_allowed_transactions too large (skipped)");
                report.problem(label + " " + l.getDetailId() + " (" + where(cif) + ") max_allowed_transactions is too large");
                continue;
            }
            LegacyLimitRow current = latestByModule.get(moduleId);
            if (current != null) {
                report.count("duplicate " + label + " rows for one module (latest kept)");
            }
            if (current == null || (l.getCreatedOn() != null
                    && (current.getCreatedOn() == null || l.getCreatedOn().isAfter(current.getCreatedOn())))) {
                latestByModule.put(moduleId, l);
            }
        }
        latestByModule.forEach((moduleId, l) -> {
            List<NewAppLimit> limits = LimitMapping.toAppLimits(entityType, entityId, cif, moduleId, l);
            if (limits.isEmpty()) {
                report.count(label + " rows with no values (skipped)");
            }
            limits.forEach(x -> report.count("app_limits " + entityType + " " + x.getLimitType()));
            out.addAll(limits);
        });
    }

    private static String where(String cif) {
        return cif == null ? "bank" : "cif " + cif;
    }
}
