package io.visionbank.usermigration.source.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.springframework.jdbc.core.RowMapper;

import java.time.OffsetDateTime;
import java.util.UUID;

import static io.visionbank.usermigration.db.RowReaders.offsetDateTime;
import static io.visionbank.usermigration.db.RowReaders.uuid;

/**
 * Row of legacy table ENT_USER_CUSTOMER (user -> customer link).
 * toString only prints non-PII fields, so pan and national id never reach the logs.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@ToString(onlyExplicitlyIncluded = true)
public class LegacyUserCustomer {

    public static final String TABLE = "ENT_USER_CUSTOMER";

    @ToString.Include
    private UUID id;
    private UUID tenantId;
    @ToString.Include
    private UUID userId;
    @ToString.Include
    private UUID customerId;
    @ToString.Include
    private String applicationStatus;
    private OffsetDateTime createdOn;
    private String createdBy;
    private OffsetDateTime updatedOn;
    private String updatedBy;
    private OffsetDateTime deletedOn;
    private String deletedBy;
    private String pan;
    private String nationalId;

    public static final String COLUMNS = String.join(", ",
            "id", "tenant_id", "user_id", "customer_id", "application_status",
            "created_on", "created_by", "updated_on", "updated_by", "deleted_on", "deleted_by",
            "pan", "national_id");

    public static final RowMapper<LegacyUserCustomer> ROW_MAPPER = (rs, i) -> LegacyUserCustomer.builder()
            .id(uuid(rs, "id"))
            .tenantId(uuid(rs, "tenant_id"))
            .userId(uuid(rs, "user_id"))
            .customerId(uuid(rs, "customer_id"))
            .applicationStatus(rs.getString("application_status"))
            .createdOn(offsetDateTime(rs, "created_on"))
            .createdBy(rs.getString("created_by"))
            .updatedOn(offsetDateTime(rs, "updated_on"))
            .updatedBy(rs.getString("updated_by"))
            .deletedOn(offsetDateTime(rs, "deleted_on"))
            .deletedBy(rs.getString("deleted_by"))
            .pan(rs.getString("pan"))
            .nationalId(rs.getString("national_id"))
            .build();

    /** True if the legacy row was soft-deleted. */
    public boolean isDeleted() {
        return deletedOn != null;
    }
}
