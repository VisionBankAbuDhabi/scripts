package io.visionbank.usermigration.input;

import io.visionbank.usermigration.destination.model.NewModule;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static io.visionbank.usermigration.input.RowParsing.applyBase;
import static io.visionbank.usermigration.input.RowParsing.blankToNull;
import static io.visionbank.usermigration.input.RowParsing.bool;
import static io.visionbank.usermigration.input.RowParsing.checkHeaders;
import static io.visionbank.usermigration.input.RowParsing.normalise;
import static io.visionbank.usermigration.input.RowParsing.union;
import static io.visionbank.usermigration.input.RowParsing.uuid;

/**
 * Parses and validates the Step 1 input file (.csv / .xlsx) whose columns follow the Module entity
 * (plus its BaseEntity audit columns). Unknown headers are rejected; the whole file is validated first and
 * any error aborts with every problem listed.
 *
 * <p>Only {@code name} is required. Defaults match the entity: module_type=other, access_type=account,
 * flags false, is_active=true, is_deleted=false. A missing id is derived from the slug (or name), so
 * reruns hit the same row. account_types is a JSON array (["savings","current"]) or values separated
 * by ';' or '|'.
 */
public final class ModuleFileReader {

    private static final Set<String> KNOWN = union(RowParsing.BASE_COLUMNS, Set.of(
            "id", "name", "moduleslug", "moduletype", "isauthoritymatrixenabled", "islimitenabled",
            "accesstype", "accounttypes"));

    private ModuleFileReader() {
    }

    public static List<NewModule> read(Path file) {
        return parse(TabularFileReader.read(file));
    }

    static List<NewModule> parse(List<TabularRow> rows) {
        List<String> errors = new ArrayList<>();
        List<NewModule> modules = new ArrayList<>();
        Set<UUID> ids = new HashSet<>();
        Set<String> slugs = new HashSet<>();

        if (rows.isEmpty()) {
            throw new IllegalArgumentException("The modules file has no data rows");
        }
        checkHeaders(rows, KNOWN, Set.of("name"), errors);

        for (TabularRow row : rows) {
            Map<String, String> v = normalise(row.getValues());
            String where = "row " + row.getRowNumber() + ": ";

            String name = blankToNull(v.get("name"));
            if (name == null) {
                errors.add(where + "name is required");
                continue;
            }
            String slug = blankToNull(v.get("moduleslug"));

            UUID id = uuid(v, "id", where, errors);
            if (id == null && blankToNull(v.get("id")) == null) {
                id = UUID.nameUUIDFromBytes(("module:" + (slug != null ? slug : name)).getBytes(StandardCharsets.UTF_8));
            }
            if (id != null && !ids.add(id)) {
                errors.add(where + "duplicate id " + id);
            }
            if (slug != null && !slugs.add(slug.toLowerCase(Locale.ROOT))) {
                errors.add(where + "duplicate module_slug '" + slug + "'");
            }

            NewModule.NewModuleBuilder<?, ?> b = NewModule.builder().id(id).name(name).moduleSlug(slug);
            String moduleType = blankToNull(v.get("moduletype"));
            if (moduleType != null) {
                b.moduleType(moduleType);
            }
            String accessType = blankToNull(v.get("accesstype"));
            if (accessType != null) {
                b.accessType(accessType);
            }
            b.accountTypes(accountTypes(v.get("accounttypes")));
            b.isAuthorityMatrixEnabled(bool(v, "isauthoritymatrixenabled", false, where, errors));
            b.isLimitEnabled(bool(v, "islimitenabled", false, where, errors));
            applyBase(b, v, where, errors);
            modules.add(b.build());
        }

        if (!errors.isEmpty()) {
            throw new IllegalArgumentException("Modules file is invalid, nothing was written:\n - "
                    + String.join("\n - ", errors));
        }
        return modules;
    }

    private static Set<String> accountTypes(String raw) {
        Set<String> out = new LinkedHashSet<>();
        String s = blankToNull(raw);
        if (s == null) {
            return out;
        }
        s = s.replaceAll("^\\[|]$", "");
        for (String part : s.split("[;|,]")) {
            String t = part.trim().replaceAll("^[\"']|[\"']$", "").trim();
            if (!t.isEmpty()) {
                out.add(t);
            }
        }
        return out;
    }
}
