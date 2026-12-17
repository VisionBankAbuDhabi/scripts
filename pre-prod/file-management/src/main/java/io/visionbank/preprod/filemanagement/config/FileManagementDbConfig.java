package io.visionbank.preprod.filemanagement.config;

import com.zaxxer.hikari.HikariDataSource;
import io.visionbank.preprod.filemanagement.db.DestinationDb;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;

/**
 * The pre-prod file-management Postgres DB. Properties live under {@code preprod.file-management.datasource}.
 * DATA WRITES ONLY: the only thing exposed to the rest of the app is {@link DestinationDb}, which refuses DDL and
 * DELETE/TRUNCATE; the DB login should only hold INSERT/UPDATE/SELECT.
 */
@Configuration
public class FileManagementDbConfig {

    @Bean(name = "fileManagementDataSource")
    @ConfigurationProperties(prefix = "preprod.file-management.datasource")
    public DataSource fileManagementDataSource() {
        return DataSourceBuilder.create().type(HikariDataSource.class).build();
    }

    @Bean
    public DestinationDb destinationDb(@Qualifier("fileManagementDataSource") DataSource dataSource) {
        return new DestinationDb(new JdbcTemplate(dataSource));
    }

    @Bean
    public PlatformTransactionManager fileManagementTransactionManager(
            @Qualifier("fileManagementDataSource") DataSource dataSource) {
        return new DataSourceTransactionManager(dataSource);
    }
}
