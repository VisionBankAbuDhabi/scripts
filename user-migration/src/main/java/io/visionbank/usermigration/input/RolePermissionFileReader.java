package io.visionbank.usermigration.input;

import io.visionbank.usermigration.destination.model.NewRoleModulePermission;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

import static io.visionbank.usermigration.input.RowParsing.applyBase;
import static io.visionbank.usermigration.input.RowParsing.blankToNull;
import static io.visionbank.usermigration.input.RowParsing.checkHeaders;
import static io.visionbank.usermigration.input.RowParsing.normalise;
import static io.visionbank.usermigration.input.RowParsing.union;
import static io.visionbank.usermigration.input.RowParsing.uuid;

/**
 * Parses and validates the Step 3 part 2 file (.csv / .xlsx): rows for {@code role_module_permission}.
 * <ul>
 *   <li>Role: {@code role_id}, or {@code role_name} (a default/template role). Module: {@code module_id}, or
 *       {@code module_slug}. If both forms are given they must agree. Every role and module must exist
 *       (in the DB, or, for roles, in the roles file of the same run).</li>
 *   <li>{@code permission}: the bitmask 1..7 (1 view, 2 initiate, 4 approve) or names joined by ; | , or +
 *       (e.g. "view;initiate", "all").</li>
 *   <li>A missing id is derived from (role, module), so reruns hit the same row.</li>
 * </ul>
 * The whole file is validated first; any error aborts with every problem listed.
 */
public final class RolePermissionFileReader {

    private static final Set<String> KNOWN = union(RowParsing.BASE_COLUMNS, Set.of(
            "id", "roleid", "rolename", "moduleid", "moduleslug", "permission"));

    private RolePermissionFileReader() {
    }

    public static List<NewRoleModulePermission> read(Path file, References refs) {
        return parse(TabularFileReader.read(file), refs);
    }

    static List<NewRoleModulePermission> parse(List<TabularRow> rows, References refs) {
        List<String> errors = new ArrayList<>();
        List<NewRoleModulePermission> out = new ArrayList<>();
        Set<UUID> ids = new HashSet<>();
        Set<String> pairs = new HashSet<>();

        if (rows.isEmpty()) {
            throw new IllegalArgumentException("The role-permissions file has no data rows");
        }
        checkHeaders(rows, KNOWN, Set.of("permission"), errors);

        for (TabularRow row : rows) {
            Map<String, String> v = normalise(row.getValues());
            String where = "row " + row.getRowNumber() + ": ";

            UUID roleId = resolve("role", "role_id", "role_name", v.get("roleid"), v.get("rolename"),
                    refs.getRoleIds()::contains,
                    name -> refs.getTemplateRoleIdsByName().getOrDefault(name.toLowerCase(Locale.ROOT), Set.of()),
                    where, errors);
            UUID moduleId = resolve("module", "module_id", "module_slug", v.get("moduleid"), v.get("moduleslug"),
                    refs.getModuleIds()::contains,
                    slug -> {
                        UUID m = refs.getModuleIdBySlug().get(slug.toLowerCase(Locale.ROOT));
                        return m == null ? Set.of() : Set.of(m);
                    },
                    where, errors);
            Short permission = permission(v.get("permission"), where, errors);
            if (roleId == null || moduleId == null || permission == null) {
                continue;
            }

            UUID id = uuid(v, "id", where, errors);
            if (id == null && blankToNull(v.get("id")) == null) {
                id = NewRoleModulePermission.derivedId(roleId, moduleId);
            }
            if (id != null && !ids.add(id)) {
                errors.add(where + "duplicate id " + id);
            }
            if (!pairs.add(roleId + "|" + moduleId)) {
                errors.add(where + "role " + roleId + " and module " + moduleId + " appear more than once");
            }

            NewRoleModulePermission.NewRoleModulePermissionBuilder<?, ?> b = NewRoleModulePermission.builder()
                    .id(id).roleId(roleId).moduleId(moduleId).permission(permission);
            applyBase(b, v, where, errors);
            out.add(b.build());
        }

        if (!errors.isEmpty()) {
            throw new IllegalArgumentException("Role-permissions file is invalid, nothing was written:\n - "
                    + String.join("\n - ", errors));
        }
        return out;
    }

    private static UUID resolve(String kind, String idCol, String nameCol, String rawId, String rawName,
                                Predicate<UUID> exists, Function<String, Set<UUID>> byName,
                                String where, List<String> errors) {
        String idText = blankToNull(rawId);
        String name = blankToNull(rawName);
        if (idText == null && name == null) {
            errors.add(where + idCol + " or " + nameCol + " is required");
            return null;
        }
        UUID byId = null;
        if (idText != null) {
            try {
                byId = UUID.fromString(idText);
                if (!exists.test(byId)) {
                    errors.add(where + idCol + " " + byId + " not found (not in the DB" + (kind.equals("role")
                            ? " nor in the roles file" : "") + ")");
                    byId = null;
                }
            } catch (IllegalArgumentException e) {
                errors.add(where + idCol + " '" + idText + "' is not a UUID");
            }
        }
        UUID resolvedByName = null;
        if (name != null) {
            Set<UUID> matches = byName.apply(name);
            if (matches.isEmpty()) {
                errors.add(where + nameCol + " '" + name + "' not found" + (kind.equals("role")
                        ? " (only default/template roles can be referenced by name)" : ""));
            } else if (matches.size() > 1) {
                errors.add(where + nameCol + " '" + name + "' is ambiguous (" + matches.size() + " matches); use " + idCol);
            } else {
                resolvedByName = matches.iterator().next();
            }
        }
        if (byId != null && resolvedByName != null && !byId.equals(resolvedByName)) {
            errors.add(where + idCol + " and " + nameCol + " point to different " + kind + "s");
            return null;
        }
        return byId != null ? byId : resolvedByName;
    }

    private static Short permission(String raw, String where, List<String> errors) {
        String s = blankToNull(raw);
        if (s == null) {
            errors.add(where + "permission is required");
            return null;
        }
        if (s.matches("\\d+")) {
            int n = Integer.parseInt(s);
            if (n < 1 || n > 7) {
                errors.add(where + "permission " + n + " must be 1..7 (1 view, 2 initiate, 4 approve, summed)");
                return null;
            }
            return (short) n;
        }
        int mask = 0;
        for (String token : s.toLowerCase(Locale.ROOT).split("[;|,+\\s]+")) {
            switch (token) {
                case "view" -> mask |= NewRoleModulePermission.VIEW;
                case "initiate" -> mask |= NewRoleModulePermission.INITIATE;
                case "approve" -> mask |= NewRoleModulePermission.APPROVE;
                case "all" -> mask |= 7;
                case "" -> { }
                default -> {
                    errors.add(where + "unknown permission '" + token + "' (use view, initiate, approve, all or 1..7)");
                    return null;
                }
            }
        }
        if (mask == 0) {
            errors.add(where + "permission '" + s + "' grants nothing");
            return null;
        }
        return (short) mask;
    }
}
