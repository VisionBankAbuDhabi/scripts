package io.visionbank.preprod.filemanagement.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

/** One row of the pdf_templates CSV. created_at / updated_at / registered_by are deliberately not carried over. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PdfTemplateRow {
    private UUID id;
    private String name;
    private String documentType;
    private String jurisdiction;
    private Integer version;
    private String description;
    private String templateContent;
    private boolean active;
}
