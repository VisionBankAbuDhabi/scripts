package io.visionbank.preprod.filemanagement;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration;

/**
 * Pre-prod loader: reads the file-management CSV exports (file_schemas, pdf_templates) and saves the rows as-is
 * (ids included) into the pre-prod file-management Postgres DB. The DataSource is defined explicitly in the
 * config package, so the Boot single-datasource auto-configuration is switched off.
 */
@SpringBootApplication(exclude = {
        DataSourceAutoConfiguration.class,
        DataSourceTransactionManagerAutoConfiguration.class,
        JdbcTemplateAutoConfiguration.class
})
public class FileManagementApplication {

    public static void main(String[] args) {
        System.exit(SpringApplication.exit(SpringApplication.run(FileManagementApplication.class, args)));
    }
}
