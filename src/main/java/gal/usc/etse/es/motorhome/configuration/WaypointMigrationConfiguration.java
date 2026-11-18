package gal.usc.etse.es.motorhome.configuration;

import gal.usc.etse.es.motorhome.service.WaypointMigrationService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.*;
import org.springframework.core.annotation.Order;

@Configuration
public class WaypointMigrationConfiguration {
    @Bean @Order(0)
    CommandLineRunner migrateWaypoints(WaypointMigrationService migration) {
        return args -> migration.migrate();
    }
}
