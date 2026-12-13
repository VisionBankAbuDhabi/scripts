package io.visionbank.usermigration.runner;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.Locale;

/**
 * Repo rule: confirm the targets before running, always (including --dry-run). Runs before anything touches
 * a database (SafetyPreflight and the steps come after it). Anything but y/yes aborts.
 * Credentials are never printed.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ConfirmTargets implements ApplicationRunner {

    private final DataSource source;
    private final DataSource entitlements;
    private final DataSource identity;

    public ConfirmTargets(@Qualifier("sourceDataSource") DataSource source,
                          @Qualifier("entitlementsDataSource") DataSource entitlements,
                          @Qualifier("identityDataSource") DataSource identity) {
        this.source = source;
        this.entitlements = entitlements;
        this.identity = identity;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        System.out.println("Source       (read-only)  : " + redact(url(source)));
        System.out.println("Entitlements (data writes): " + redact(url(entitlements)));
        System.out.println("Identity     (data writes): " + redact(url(identity)));
        System.out.print("Are you sure you want to run the script on these databases? [y/N] ");
        System.out.flush();

        String answer = new BufferedReader(new InputStreamReader(System.in)).readLine();
        String a = answer == null ? "" : answer.trim().toLowerCase(Locale.ROOT);
        if (!a.equals("y") && !a.equals("yes")) {
            System.err.println("Aborted. Update BOPORTAL_DB_URL (source), MIGRATION_ENTITLEMENTS_DB_URL and/or "
                    + "MIGRATION_IDENTITY_DB_URL to point at the databases you want, then run again.");
            System.exit(1);
        }
    }

    private static String url(DataSource ds) {
        return ((HikariDataSource) ds).getJdbcUrl();
    }

    private static String redact(String jdbcUrl) {
        return jdbcUrl == null ? "(not set)"
                : jdbcUrl.replaceAll("(?i)(password|pwd)=[^;&]*", "$1=***");
    }
}
