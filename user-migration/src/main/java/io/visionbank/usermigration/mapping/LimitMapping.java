package io.visionbank.usermigration.mapping;

import io.visionbank.usermigration.destination.model.NewAppLimit;
import io.visionbank.usermigration.source.model.LegacyLimitRow;
import io.visionbank.usermigration.steps.UserMigrationSettings;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Pure mapping of one legacy limit row (daily and per-transaction together) to the new app_limits rows (one each),
 * the same for user, corporate and bank limits:
 * <ul>
 *   <li>daily_total: min_limit and max_limit as in legacy, max_transactions = max_allowed_transactions;</li>
 *   <li>per_transaction: min 1, max = transaction_limit, no transaction count.</li>
 * </ul>
 * Currency is USD; amounts are copied as they are (whole units). A row is left out when it has nothing to say.
 */
public final class LimitMapping {

    private LimitMapping() {
    }

    /** @param cif null for bank limits */
    public static List<NewAppLimit> toAppLimits(String entityType, String entityId, String cif, UUID moduleId,
                                                LegacyLimitRow l) {
        List<NewAppLimit> out = new ArrayList<>(2);
        if (l.getMinLimit() != null || l.getMaxLimit() != null || l.getMaxAllowedTransactions() != null) {
            out.add(base(entityType, entityId, cif, moduleId, UserMigrationSettings.LIMIT_TYPE_DAILY)
                    .minLimit(l.getMinLimit()).maxLimit(l.getMaxLimit())
                    .maxTransactions(count(l.getMaxAllowedTransactions())).build());
        }
        if (l.getTransactionLimit() != null) {
            out.add(base(entityType, entityId, cif, moduleId, UserMigrationSettings.LIMIT_TYPE_PER_TRANSACTION)
                    .minLimit(UserMigrationSettings.PER_TRANSACTION_MIN).maxLimit(l.getTransactionLimit()).build());
        }
        return out;
    }

    private static NewAppLimit.NewAppLimitBuilder<?, ?> base(String entityType, String entityId, String cif,
                                                             UUID moduleId, String type) {
        return NewAppLimit.builder()
                .id(NewAppLimit.derivedId(entityType, entityId, cif, type, moduleId, null))
                .entityType(entityType).entityId(entityId).cif(cif)
                .limitType(type).moduleId(moduleId).limitCurrency(UserMigrationSettings.LIMIT_CURRENCY);
    }

    /** max_transactions is an int in the new DB. */
    private static Integer count(BigDecimal v) {
        return v == null ? null : v.intValueExact();
    }

    /** True if the daily transaction count fits the new column. */
    public static boolean countFits(BigDecimal v) {
        try {
            if (v != null) {
                v.intValueExact();
            }
            return true;
        } catch (ArithmeticException e) {
            return false;
        }
    }
}
