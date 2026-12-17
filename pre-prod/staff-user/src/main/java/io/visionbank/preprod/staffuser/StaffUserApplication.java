package io.visionbank.preprod.staffuser;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration;

/**
 * Pre-prod loader: reads the staff-plane CSV exports (staff_module, staff_role, staff_role_module_permission, staff_role_directory_group, staff_user_role) and saves the rows as-is
 * (ids included) into the pre-prod staff-user (entitlements) Postgres DB. The DataSource is defined explicitly in the
 * config package, so the Boot single-datasource auto-configuration is switched off.
 */
@SpringBootApplication(exclude = {
        DataSourceAutoConfiguration.class,
        DataSourceTransactionManagerAutoConfiguration.class,
        JdbcTemplateAutoConfiguration.class
})
public class StaffUserApplication {

    public static void main(String[] args) {
        System.exit(SpringApplication.exit(SpringApplication.run(StaffUserApplication.class, args)));
    }
}
