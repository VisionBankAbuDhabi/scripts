package io.visionbank.preprod.staffuser.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** One column that is copied from the CSV into the table. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ColumnSpec {

    public enum Type { UUID, TEXT, BOOLEAN, SMALLINT }

    private String name;
    private Type type;
    /** The CSV must have this column and a value in every row (unless {@link #defaultValue} covers it). */
    private boolean required;
    /** Used when the CSV column is absent or the cell is empty / NULL. */
    private Object defaultValue;
    /** Table whose {@code id} this column points at (foreign key), or null. */
    private String references;
    /** Part of the row's identity: a row whose key is already in the DB is skipped. */
    private boolean key;
}
