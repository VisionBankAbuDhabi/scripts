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
 * DESTINATION 1 of 2: the new ENTITLEMENTS Postgres DB (modules, roles, permissions, limits, auth-matrix).
 * Properties live under {@code migration.entitlements.datasource}.
 * <p>
 * DATA WRITES ONLY, no schema changes (same three layers as the source rule: DB grants of
 * INSERT/UPDATE/SELECT only, checked by {@code SafetyPreflight}; only {@link DestinationDb} is exposed;
 * no Liquibase/Flyway/Hibernate ddl on the classpath).
 * <p>
 * Has its own transaction manager. Transactions do NOT span the entitlements and identity DBs, so steps
 * that write to both must be safe to rerun.
 */
@Configuration
public class EntitlementsDbConfig {

    @Bean(name = "entitlementsDataSource")
    @ConfigurationProperties(prefix = "migration.entitlements.datasource")
    public DataSource entitlementsDataSource() {
        return DataSourceBuilder.create().type(HikariDataSource.class).build();
    }

    @Bean(name = "entitlementsDb")
    public DestinationDb entitlementsDb(@Qualifier("entitlementsDataSource") DataSource dataSource) {
        return new DestinationDb("entitlements", new JdbcTemplate(dataSource));
    }

    @Bean(name = "entitlementsTransactionManager")
    public PlatformTransactionManager entitlementsTransactionManager(
            @Qualifier("entitlementsDataSource") DataSource dataSource) {
        return new DataSourceTransactionManager(dataSource);
    }
}
