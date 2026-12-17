package io.visionbank.preprod.filemanagement.input;

import io.visionbank.preprod.filemanagement.model.PdfTemplateRow;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.util.List;

/**
 * pdf_templates CSV: id, name, description, template_content, registered_by, active, created_at, updated_at,
 * document_type, jurisdiction, version.
 */
@Component
public class PdfTemplateCsvReader {

    public List<PdfTemplateRow> read(Path file) {
        List<CSVRecord> records = CsvReader.read(file, "id", "name", "template_content");
        return records.stream().map(r -> PdfTemplateRow.builder()
                .id(CsvReader.uuid(r, "id"))
                .name(CsvReader.required(r, "name"))
                .documentType(CsvReader.text(r, "document_type"))
                .jurisdiction(CsvReader.text(r, "jurisdiction"))
                .version(CsvReader.integer(r, "version"))
                .description(CsvReader.text(r, "description"))
                .templateContent(CsvReader.required(r, "template_content"))
                .active(CsvReader.bool(r, "active", true))
                .build()).toList();
    }
}
