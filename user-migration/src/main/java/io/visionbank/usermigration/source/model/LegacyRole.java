package io.visionbank.usermigration.source.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.jdbc.core.RowMapper;

import java.time.OffsetDateTime;
import java.util.UUID;

import static io.visionbank.usermigration.db.RowReaders.bool;
import static io.visionbank.usermigration.db.RowReaders.offsetDateTime;
import static io.visionbank.usermigration.db.RowReaders.uuid;

/** Row of legacy table ENT_ROLE. {@code hidden} (is_hidden) is NOT NULL in the source, so it is a primitive. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LegacyRole {

    public static final String TABLE = "ENT_ROLE";

    private UUID id;
    private UUID tenantId;
    private String name;
    private String description;
    private String status;
    private OffsetDateTime createdOn;
    private String createdBy;
    private OffsetDateTime updatedOn;
    private String updatedBy;
    private OffsetDateTime deletedOn;
    private String deletedBy;
    private UUID parentRoleId;
    private boolean hidden;
    private UUID departmentId;
    private String roleSlug;
    private String referenceNo;
    private String type;

    public static final String COLUMNS = String.join(", ",
            "id", "tenant_id", "name", "description", "status",
            "created_on", "created_by", "updated_on", "updated_by", "deleted_on", "deleted_by",
            "parent_role_id", "is_hidden", "department_id", "role_slug", "reference_no", "type");

    public static final RowMapper<LegacyRole> ROW_MAPPER = (rs, i) -> LegacyRole.builder()
            .id(uuid(rs, "id"))
            .tenantId(uuid(rs, "tenant_id"))
            .name(rs.getString("name"))
            .description(rs.getString("description"))
            .status(rs.getString("status"))
            .createdOn(offsetDateTime(rs, "created_on"))
            .createdBy(rs.getString("created_by"))
            .updatedOn(offsetDateTime(rs, "updated_on"))
            .updatedBy(rs.getString("updated_by"))
            .deletedOn(offsetDateTime(rs, "deleted_on"))
            .deletedBy(rs.getString("deleted_by"))
            .parentRoleId(uuid(rs, "parent_role_id"))
            .hidden(Boolean.TRUE.equals(bool(rs, "is_hidden")))
            .departmentId(uuid(rs, "department_id"))
            .roleSlug(rs.getString("role_slug"))
            .referenceNo(rs.getString("reference_no"))
            .type(rs.getString("type"))
            .build();

    /** True if the legacy row was soft-deleted. */
    public boolean isDeleted() {
        return deletedOn != null;
    }
}
