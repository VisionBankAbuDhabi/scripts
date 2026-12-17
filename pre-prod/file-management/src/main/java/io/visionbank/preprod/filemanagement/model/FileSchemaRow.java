package io.visionbank.preprod.filemanagement.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

/** One row of file_schemas.csv. created_at / updated_at / registered_by are deliberately not carried over. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FileSchemaRow {
    private UUID id;
    private String name;
    private String description;
    private String columnsJson;
    private boolean active;
}
