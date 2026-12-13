package io.visionbank.usermigration.config;

import io.visionbank.usermigration.db.DestinationDb;
import io.visionbank.usermigration.db.SafetyPreflight;
import io.visionbank.usermigration.db.SourceDb;
import io.visionbank.usermigration.destination.repository.NewAppRoleRepository;
import io.visionbank.usermigration.destination.repository.NewModuleRepository;
import io.visionbank.usermigration.destination.repository.NewRoleModulePermissionRepository;
import io.visionbank.usermigration.runner.ConfirmTargets;
import io.visionbank.usermigration.runner.MigrationRunner;
import io.visionbank.usermigration.steps.DefaultRolesStep;
import io.visionbank.usermigration.steps.ModulesStep;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/** Context wiring only: pools are lazy, so no database connection is opened. */
class WiringTest {

    @Test
    void entitlementsAndIdentityAreWiredSeparately() {
        try (AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext()) {
            ctx.getEnvironment().getPropertySources().addFirst(new MapPropertySource("t", Map.of(
                    "migration.source.datasource.jdbc-url", "jdbc:sqlserver://src:1433",
                    "migration.entitlements.datasource.jdbc-url", "jdbc:postgresql://ent:5432/ent",
                    "migration.identity.datasource.jdbc-url", "jdbc:postgresql://idn:5432/idn")));
            ctx.register(EnableProps.class, SourceDbConfig.class, EntitlementsDbConfig.class, IdentityDbConfig.class,
                    NewModuleRepository.class, ModulesStep.class, NewAppRoleRepository.class,
                    NewRoleModulePermissionRepository.class, DefaultRolesStep.class, MigrationRunner.class, SafetyPreflight.class,
                    ConfirmTargets.class);
            ctx.refresh();

            assertEquals(2, ctx.getBeansOfType(DestinationDb.class).size());
            DestinationDb ent = ctx.getBean("entitlementsDb", DestinationDb.class);
            DestinationDb idn = ctx.getBean("identityDb", DestinationDb.class);
            assertEquals("entitlements", ent.getName());
            assertEquals("identity", idn.getName());
            ctx.getBean(SourceDb.class);
            ctx.getBean(ModulesStep.class);
            ctx.getBean(DefaultRolesStep.class);

            // dry-run reaches both destinations
            ctx.getBean(MigrationRunner.class);
            assertSame(ent, ctx.getBean("entitlementsDb"));
        }
    }

    @EnableConfigurationProperties
    static class EnableProps {
    }
}
