package io.visionbank.usermigration.steps;

import io.visionbank.usermigration.destination.repository.NewModuleRepository;
import io.visionbank.usermigration.input.ModuleMapFileReader;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Loads and checks the legacy-to-new module map shared by the steps that migrate limits. */
final class ModuleMaps {

    private ModuleMaps() {
    }

    /** Legacy module slug (lower-case) -> new module id, from {@code --module-map-file}; every id must exist. */
    static Map<String, UUID> load(StepContext context, int step, NewModuleRepository modules) {
        Path file = context.option("module-map-file").map(Path::of).orElseThrow(() -> new IllegalArgumentException(
                "Step " + step + " needs --module-map-file=/path/to/module-map.xlsx (or .csv) with the new module 'id' "
                        + "and 'Legacy DB module slug' columns, to migrate limits"));
        Map<String, UUID> map = ModuleMapFileReader.read(file);
        Set<UUID> existing = modules.findAllIds();
        List<String> unknown = map.entrySet().stream().filter(e -> !existing.contains(e.getValue()))
                .map(e -> e.getKey() + " -> " + e.getValue()).toList();
        if (!unknown.isEmpty()) {
            throw new IllegalStateException("The module map points to modules that are not in the entitlements DB "
                    + "(run step 1 first, or fix the map): " + String.join(", ", unknown));
        }
        return map;
    }
}
