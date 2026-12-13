package io.visionbank.usermigration.input;

import io.visionbank.usermigration.destination.model.NewAppRole;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static io.visionbank.usermigration.input.RowParsing.applyBase;
import static io.visionbank.usermigration.input.RowParsing.blankToNull;
import static io.visionbank.usermigration.input.RowParsing.checkHeaders;
import static io.visionbank.usermigration.input.RowParsing.normalise;
import static io.visionbank.usermigration.input.RowParsing.union;
import static io.visionbank.usermigration.input.RowParsing.uuid;

/**
 * Parses and validates the Step 3 part 1 file (.csv / .xlsx): default roles for the {@code app_role} table,
 * columns following the AppRole entity (plus BaseEntity audit columns). {@code name} and {@code type} are
 * required; {@code cif} blank means a template (bank catalogue) role; status defaults to ACTIVE. A missing id
 * is derived from (cif, name), so reruns hit the same row. The role type is not checked against the RoleType
 * enum here (the DB will reject an unknown value).
 */
public final class RoleFileReader {

    private static final Set<String> KNOWN = union(RowParsing.BASE_COLUMNS, Set.of(
            "id", "name", "type", "cif", "templateroleid", "status"));

    private RoleFileReader() {
    }

    public static List<NewAppRole> read(Path file) {
        return parse(TabularFileReader.read(file));
    }

    static List<NewAppRole> parse(List<TabularRow> rows) {
        List<String> errors = new ArrayList<>();
        List<NewAppRole> roles = new ArrayList<>();
        Set<UUID> ids = new HashSet<>();
        Set<String> keys = new HashSet<>();

        if (rows.isEmpty()) {
            throw new IllegalArgumentException("The roles file has no data rows");
        }
        checkHeaders(rows, KNOWN, Set.of("name", "type"), errors);

        for (TabularRow row : rows) {
            Map<String, String> v = normalise(row.getValues());
            String where = "row " + row.getRowNumber() + ": ";

            String name = blankToNull(v.get("name"));
            String type = blankToNull(v.get("type"));
            if (name == null) {
                errors.add(where + "name is required");
            }
            if (type == null) {
                errors.add(where + "type is required");
            }
            if (name == null || type == null) {
                continue;
            }
            String cif = blankToNull(v.get("cif"));

            UUID id = uuid(v, "id", where, errors);
            if (id == null && blankToNull(v.get("id")) == null) {
                id = NewAppRole.derivedId(cif, name);
            }
            if (id != null && !ids.add(id)) {
                errors.add(where + "duplicate id " + id);
            }
            if (!keys.add((cif == null ? "" : cif.toLowerCase(Locale.ROOT)) + "|" + name.toLowerCase(Locale.ROOT))) {
                errors.add(where + "duplicate role '" + name + "' for cif " + (cif == null ? "(template)" : cif));
            }

            NewAppRole.NewAppRoleBuilder<?, ?> b = NewAppRole.builder()
                    .id(id).name(name).type(type).cif(cif)
                    .templateRoleId(uuid(v, "templateroleid", where, errors));
            String status = blankToNull(v.get("status"));
            if (status != null) {
                b.status(status);
            }
            applyBase(b, v, where, errors);
            roles.add(b.build());
        }

        if (!errors.isEmpty()) {
            throw new IllegalArgumentException("Roles file is invalid, nothing was written:\n - "
                    + String.join("\n - ", errors));
        }
        return roles;
    }
}
