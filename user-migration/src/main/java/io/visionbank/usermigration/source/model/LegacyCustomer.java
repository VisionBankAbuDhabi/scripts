package io.visionbank.usermigration.source.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.springframework.jdbc.core.RowMapper;

import java.time.OffsetDateTime;
import java.util.UUID;

import static io.visionbank.usermigration.db.RowReaders.bool;
import static io.visionbank.usermigration.db.RowReaders.integer;
import static io.visionbank.usermigration.db.RowReaders.offsetDateTime;
import static io.visionbank.usermigration.db.RowReaders.uuid;

/**
 * Row of legacy table CUS_CUSTOMER (read-only projection).
 * toString only prints non-PII fields, so pan, card number, names and address never reach the logs.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@ToString(onlyExplicitlyIncluded = true)
public class LegacyCustomer {

    public static final String TABLE = "CUS_CUSTOMER";

    @ToString.Include
    private UUID id;
    private UUID tenantId;
    @ToString.Include
    private String rimNo;
    private UUID customerSectorId;
    @ToString.Include
    private String applicationStatus;
    private OffsetDateTime createdOn;
    private String createdBy;
    private OffsetDateTime updatedOn;
    private String updatedBy;
    private OffsetDateTime deletedOn;
    private String deletedBy;
    private String name;
    private String nationalityId;
    private String pan;
    private String cardNo;
    private String employeeCode;
    private String cusIdTypeCode;
    private Integer salaryProviderId;
    private String nameAr;
    private String address;
    private String corpNameAr;
    private String legalNatureCode;
    private String ecoActivityCode;
    private String categoryCode;
    private String organizationCode;
    private String commRegNo;
    private Boolean userConsent;




    public static final String COLUMNS = String.join(", ",
            "id", "tenant_id", "rim_no", "customer_sector_id", "application_status",
            "created_on", "created_by", "updated_on", "updated_by", "deleted_on", "deleted_by",
            "name", "nationality_id", "pan", "card_no", "employee_code", "cus_id_type_code",
            "salary_provider_id", "name_ar", "address", "corp_name_ar", "legal_nature_code",
            "eco_activity_code", "category_code", "organization_code", "comm_reg_no", "user_consent");

    public static final RowMapper<LegacyCustomer> ROW_MAPPER = (rs, i) -> LegacyCustomer.builder()
            .id(uuid(rs, "id"))
            .tenantId(uuid(rs, "tenant_id"))
            .rimNo(rs.getString("rim_no"))
            .customerSectorId(uuid(rs, "customer_sector_id"))
            .applicationStatus(rs.getString("application_status"))
            .createdOn(offsetDateTime(rs, "created_on"))
            .createdBy(rs.getString("created_by"))
            .updatedOn(offsetDateTime(rs, "updated_on"))
            .updatedBy(rs.getString("updated_by"))
            .deletedOn(offsetDateTime(rs, "deleted_on"))
            .deletedBy(rs.getString("deleted_by"))
            .name(rs.getString("name"))
            .nationalityId(rs.getString("nationality_id"))
            .pan(rs.getString("pan"))
            .cardNo(rs.getString("card_no"))
            .employeeCode(rs.getString("employee_code"))
            .cusIdTypeCode(rs.getString("cus_id_type_code"))
            .salaryProviderId(integer(rs, "salary_provider_id"))
            .nameAr(rs.getString("name_ar"))
            .address(rs.getString("address"))
            .corpNameAr(rs.getString("corp_name_ar"))
            .legalNatureCode(rs.getString("legal_nature_code"))
            .ecoActivityCode(rs.getString("eco_activity_code"))
            .categoryCode(rs.getString("category_code"))
            .organizationCode(rs.getString("organization_code"))
            .commRegNo(rs.getString("comm_reg_no"))
            .userConsent(bool(rs, "user_consent"))
            .build();



    /** True if the legacy row was soft-deleted. */
    public boolean isDeleted() {
        return deletedOn != null;
    }
}
