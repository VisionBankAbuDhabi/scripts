package io.visionbank.usermigration.steps;

import io.visionbank.usermigration.input.CifFileReader;
import io.visionbank.usermigration.source.repository.LegacyCustomerLookup;
import lombok.extern.slf4j.Slf4j;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The CIFs a step works on: the {@code --cifs-file} list if it is given and has rows, otherwise ALL customers of the
 * legacy CUS_CUSTOMER table (rim_no, not soft-deleted).
 */
@Slf4j
final class CifSource {

    /** app_role.cif is 64 characters. */
    private static final int MAX_LENGTH = 64;

    private CifSource() {
    }

    static List<String> load(StepContext context, LegacyCustomerLookup customers) {
        Optional<String> file = context.option("cifs-file");
        if (file.isPresent()) {
            List<String> fromFile = CifFileReader.read(Path.of(file.get()));
            if (!fromFile.isEmpty()) {
                log.info("{} CIFs from the list {}", fromFile.size(), file.get());
                return fromFile;
            }
            log.warn("The CIF list {} is empty", file.get());
        }
        List<String> all = new ArrayList<>(customers.findAllCifs());
        int before = all.size();
        all.removeIf(cif -> cif.length() > MAX_LENGTH);
        if (all.size() < before) {
            log.warn("{} legacy CIFs longer than {} characters were left out", before - all.size(), MAX_LENGTH);
        }
        if (all.isEmpty()) {
            throw new IllegalStateException("No CIF list was given and the legacy CUS_CUSTOMER table has no usable CIF");
        }
        log.warn("No CIF list (missing or empty): using ALL {} CIFs from the legacy CUS_CUSTOMER table", all.size());
        return all;
    }
}
