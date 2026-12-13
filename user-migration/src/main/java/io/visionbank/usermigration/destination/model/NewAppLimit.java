package io.visionbank.usermigration.destination.model;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** A row of the ENTITLEMENTS DB's {@code app_limits}. Enum columns are written as their names. */
@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class NewAppLimit extends BaseRow {

    private UUID id;
    /** user, corporate, bank or bank_corporate. */
    private String entityType;
    /** For a user: the customer_ref. */
    private String entityId;
    private String cif;
    /** daily_total or per_transaction. */
    private String limitType;
    private UUID moduleId;
    private String accountNumber;
    private String limitCurrency;
    private BigDecimal minLimit;
    private BigDecimal maxLimit;
    private Integer maxTransactions;

    /** Deterministic id: a rerun updates the same row. */
    public static UUID derivedId(String entityType, String entityId, String cif, String limitType, UUID moduleId,
                                 String accountNumber) {
        return UUID.nameUUIDFromBytes(("limit:" + entityType + ":" + entityId + ":" + cif + ":" + limitType + ":"
                + moduleId + ":" + (accountNumber == null ? "" : accountNumber)).getBytes(StandardCharsets.UTF_8));
    }
}
