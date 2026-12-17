package io.visionbank.usermigration.config;

import com.zaxxer.hikari.HikariDataSource;
import io.visionbank.usermigration.db.DestinationDb;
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
 * DESTINATION 2 of 2: the new IDENTITY Postgres DB (users and their details).
 * Properties live under {@code migration.identity.datasource}.
 * Same rules as the entitlements DB: data writes only, no schema changes.
 */
@Configuration
public class IdentityDbConfig {

    @Bean(name = "identityDataSource")
    @ConfigurationProperties(prefix = "migration.identity.datasource")
    public DataSource identityDataSource() {
        return DataSourceBuilder.create().type(HikariDataSource.class).build();
    }

    @Bean(name = "identityDb")
    public DestinationDb identityDb(@Qualifier("identityDataSource") DataSource dataSource) {
        return new DestinationDb("identity", new JdbcTemplate(dataSource));
    }

    @Bean(name = "identityTransactionManager")
    public PlatformTransactionManager identityTransactionManager(
            @Qualifier("identityDataSource") DataSource dataSource) {
        return new DataSourceTransactionManager(dataSource);
    }
}
