package io.visionbank.preprod.filemanagement.input;

import io.visionbank.preprod.filemanagement.model.FileSchemaRow;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.util.List;

/** file_schemas.csv: id, name, description, columns_json, registered_by, active, created_at, updated_at. */
@Component
public class FileSchemaCsvReader {

    public List<FileSchemaRow> read(Path file) {
        List<CSVRecord> records = CsvReader.read(file, "id", "name", "columns_json");
        return records.stream().map(r -> FileSchemaRow.builder()
                .id(CsvReader.uuid(r, "id"))
                .name(CsvReader.required(r, "name"))
                .description(CsvReader.text(r, "description"))
                .columnsJson(CsvReader.required(r, "columns_json"))
                .active(CsvReader.bool(r, "active", true))
                .build()).toList();
    }
}
