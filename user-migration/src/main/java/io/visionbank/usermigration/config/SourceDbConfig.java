package io.visionbank.usermigration.config;

import com.zaxxer.hikari.HikariDataSource;
import io.visionbank.usermigration.db.SourceDb;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;

/**
 * SOURCE (legacy) database: the PoB / BO-portal MSSQL DB.
 * <p>
 * Same connection approach as {@code OnboardingJpaConfig} in the transactions service (whose name is
 * misleading: it is really the PoB DB): properties bound from a prefix, MSSQL driver, credentials from
 * the BOPORTAL_DB_* env vars. Here the properties live under {@code migration.source.datasource}.
 * <p>
 * READ-ONLY by design, in three layers:
 * <ol>
 *   <li>the DB login should only have db_datareader (the real guarantee; the MSSQL driver ignores the JDBC
 *       read-only hint, so it is not relied on);</li>
 *   <li>{@code SafetyPreflight} aborts at startup if the login can write;</li>
 *   <li>only {@link SourceDb} is exposed (SELECT-only); no raw JdbcTemplate/DataSource bean for callers.</li>
 * </ol>
 */
@Configuration
public class SourceDbConfig {

    @Bean(name = "sourceDataSource")
    @ConfigurationProperties(prefix = "migration.source.datasource")
    public DataSource sourceDataSource() {
        return DataSourceBuilder.create().type(HikariDataSource.class).build();
    }

    @Bean
    public SourceDb sourceDb(@Qualifier("sourceDataSource") DataSource dataSource) {
        return new SourceDb(new JdbcTemplate(dataSource));
    }
}
