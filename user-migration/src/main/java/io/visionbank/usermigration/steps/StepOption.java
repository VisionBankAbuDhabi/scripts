package io.visionbank.usermigration.steps;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** A command-line option a step reads, e.g. {@code --cifs-file=...}; lets the menu ask for it. */
@Getter
@AllArgsConstructor
public class StepOption {

    /** Without the leading dashes, e.g. "cifs-file". */
    private final String name;
    private final String description;
    /** Optional options may be left blank in the menu (the step decides whether it can run without). */
    private final boolean required;
    /** File name (without extension) looked up in the source-of-truth/ folder, as .csv or .xlsx, e.g. "cifs". */
    private final String sampleName;
}
