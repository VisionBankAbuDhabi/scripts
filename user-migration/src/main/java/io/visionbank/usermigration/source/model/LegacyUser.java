package io.visionbank.usermigration.source.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.springframework.jdbc.core.RowMapper;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import static io.visionbank.usermigration.db.RowReaders.bool;
import static io.visionbank.usermigration.db.RowReaders.localDate;
import static io.visionbank.usermigration.db.RowReaders.offsetDateTime;
import static io.visionbank.usermigration.db.RowReaders.uuid;

/**
 * Row of legacy table ENT_USER (read-only projection): only the columns the migration uses.
 * toString prints no personal data (no names, email, phone, ids, password hash).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@ToString(onlyExplicitlyIncluded = true)
public class LegacyUser {

    public static final String TABLE = "ENT_USER";

    public static final String COLUMNS = String.join(", ",
            "u.id", "u.first_name", "u.last_name", "u.middle_name", "u.email", "u.contact_no",
            "u.gender", "u.date_of_birth", "u.nationality_id", "u.status", "u.created_on", "u.created_by",
            "u.updated_on", "u.updated_by", "u.deleted_on", "u.deleted_by", "u.is_locked", "u.locked_reason",
            "u.user_name", "u.user_type", "u.national_id", "u.national_id_expiry", "u.last_login", "u.is_super_admin",
            "u.passport_no", "u.passport_nationality", "u.passport_issue_date", "u.passport_expiry");

    public static final RowMapper<LegacyUser> ROW_MAPPER = (rs, i) -> LegacyUser.builder()
            .id(uuid(rs, "id"))
            .firstName(rs.getString("first_name"))
            .lastName(rs.getString("last_name"))
            .middleName(rs.getString("middle_name"))
            .email(rs.getString("email"))
            .contactNo(rs.getString("contact_no"))
            .gender(rs.getString("gender"))
            .dateOfBirth(localDate(rs, "date_of_birth"))
            .nationalityId(rs.getString("nationality_id"))
            .status(rs.getString("status"))
            .createdOn(offsetDateTime(rs, "created_on"))
            .createdBy(rs.getString("created_by"))
            .updatedOn(offsetDateTime(rs, "updated_on"))
            .updatedBy(rs.getString("updated_by"))
            .deletedOn(offsetDateTime(rs, "deleted_on"))
            .deletedBy(rs.getString("deleted_by"))
            .isLocked(bool(rs, "is_locked"))
            .lockedReason(rs.getString("locked_reason"))
            .userName(rs.getString("user_name"))
            .userType(rs.getString("user_type"))
            .nationalId(rs.getString("national_id"))
            .nationalIdExpiry(localDate(rs, "national_id_expiry"))
            .lastLogin(offsetDateTime(rs, "last_login"))
            .isSuperAdmin(bool(rs, "is_super_admin"))
            .passportNo(rs.getString("passport_no"))
            .passportNationality(rs.getString("passport_nationality"))
            .passportIssueDate(localDate(rs, "passport_issue_date"))
            .passportExpiry(localDate(rs, "passport_expiry"))
            .build();

    @ToString.Include
    private UUID id;
    private String firstName;
    private String lastName;
    private String middleName;
    private String email;
    private String contactNo;
    private String gender;
    private LocalDate dateOfBirth;
    private String nationalityId;
    @ToString.Include
    private String status;
    private OffsetDateTime createdOn;
    private String createdBy;
    private OffsetDateTime updatedOn;
    private String updatedBy;
    private OffsetDateTime deletedOn;
    private String deletedBy;
    private Boolean isLocked;
    private String lockedReason;
    private String userName;
    private String userType;
    private String nationalId;
    private LocalDate nationalIdExpiry;
    private OffsetDateTime lastLogin;
    /** ENT_USER.is_super_admin: true means the user is a CSA. */
    private Boolean isSuperAdmin;
    private String passportNo;
    /** A country name, e.g. "India"; looked up in the nationality master. */
    private String passportNationality;
    private LocalDate passportIssueDate;
    private LocalDate passportExpiry;

    /** True if the legacy user row was soft-deleted. */
    public boolean isDeleted() {
        return deletedOn != null;
    }
}
