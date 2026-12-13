package io.visionbank.usermigration.input;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * What already exists (in the DB, plus roles coming from the roles file in the same run), so the
 * role-permission file can be validated and its role_name / module_slug resolved to ids before any write.
 */
@Getter
@AllArgsConstructor
public class References {

    private final Set<UUID> roleIds;
    /** Template (cif = null) role ids by lower-case name; more than one id means the name is ambiguous. */
    private final Map<String, Set<UUID>> templateRoleIdsByName;
    private final Set<UUID> moduleIds;
    /** Module ids by lower-case module_slug. */
    private final Map<String, UUID> moduleIdBySlug;
}
