package io.visionbank.preprod.staffuser.config;

import com.zaxxer.hikari.HikariDataSource;
import io.visionbank.preprod.staffuser.db.DestinationDb;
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
 * The pre-prod entitlements Postgres DB (staff plane tables). Properties live under {@code preprod.entitlements.datasource}.
 * DATA WRITES ONLY: the only thing exposed to the rest of the app is {@link DestinationDb}, which refuses DDL and
 * DELETE/TRUNCATE; the DB login should only hold INSERT/UPDATE/SELECT.
 */
@Configuration
public class EntitlementsDbConfig {

    @Bean(name = "entitlementsDataSource")
    @ConfigurationProperties(prefix = "preprod.entitlements.datasource")
    public DataSource entitlementsDataSource() {
        return DataSourceBuilder.create().type(HikariDataSource.class).build();
    }

    @Bean
    public DestinationDb destinationDb(@Qualifier("entitlementsDataSource") DataSource dataSource) {
        return new DestinationDb(new JdbcTemplate(dataSource));
    }

    @Bean
    public PlatformTransactionManager entitlementsTransactionManager(
            @Qualifier("entitlementsDataSource") DataSource dataSource) {
        return new DataSourceTransactionManager(dataSource);
    }
}
