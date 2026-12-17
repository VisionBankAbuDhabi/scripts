package io.visionbank.preprod.filemanagement.runner;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.util.Locale;

/**
 * Repo rule: confirm the target before running, always (including --dry-run), before anything touches the DB.
 * Anything but y/yes aborts. Credentials are never printed.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ConfirmTarget implements ApplicationRunner {

    private final DataSource dataSource;
    private final Prompter prompter;

    public ConfirmTarget(@Qualifier("fileManagementDataSource") DataSource dataSource, Prompter prompter) {
        this.dataSource = dataSource;
        this.prompter = prompter;
    }

    @Override
    public void run(ApplicationArguments args) {
        String url = ((HikariDataSource) dataSource).getJdbcUrl();
        System.out.println("File-management DB (data writes): "
                + (url == null ? "(not set)" : url.replaceAll("(?i)(password|pwd)=[^;&]*", "$1=***")));
        String answer = prompter.ask("Are you sure you want to run the script on this database? [y/N] ");
        String a = answer == null ? "" : answer.trim().toLowerCase(Locale.ROOT);
        if (!a.equals("y") && !a.equals("yes")) {
            System.err.println("Aborted. Update FILE_MANAGEMENT_DB_URL to point at the database you want, "
                    + "then run again.");
            System.exit(1);
        }
    }
}
