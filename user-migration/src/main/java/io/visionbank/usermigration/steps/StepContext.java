package io.visionbank.usermigration.steps;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.boot.ApplicationArguments;

import java.util.List;
import java.util.Optional;

/**
 * Run-wide settings handed to every step. In dry-run, destination writes are no-ops (enforced in DestinationDb).
 * Step-specific inputs come from command-line options, e.g. {@code --modules-file=/path/modules.csv}.
 */
@Getter
@AllArgsConstructor
public class StepContext {

    private final boolean dryRun;
    private final ApplicationArguments args;

    /** Value of {@code --name=value}, if given. */
    public Optional<String> option(String name) {
        List<String> values = args.getOptionValues(name);
        return values == null || values.isEmpty() ? Optional.empty() : Optional.of(values.get(0));
    }
}
