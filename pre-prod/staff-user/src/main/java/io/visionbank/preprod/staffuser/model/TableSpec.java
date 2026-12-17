package io.visionbank.preprod.staffuser.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** How one table is loaded: its CSV file, the columns copied as-is, and whether it has audit timestamps. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TableSpec {
    private String table;
    private String csvFile;
    private List<ColumnSpec> columns;
    /** True when the table has created_at (NOT NULL) and updated_at: the DB sets them, they are never read from the CSV. */
    private boolean audited;

    public List<ColumnSpec> keyColumns() {
        return columns.stream().filter(ColumnSpec::isKey).toList();
    }
}
