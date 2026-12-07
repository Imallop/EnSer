package gal.usc.etse.es.motorhome.service;

import gal.usc.etse.es.motorhome.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class RouteMappingTest {
    @Test void entityRelationshipsAndRepositoryQueriesAreValidWithoutDatabase() {
        var factory = new LocalContainerEntityManagerFactoryBean();
        factory.setPackagesToScan("gal.usc.etse.es.motorhome.model.entity");
        factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        factory.setJpaPropertyMap(Map.of("hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect",
                "hibernate.boot.allow_jdbc_metadata_access", "false", "hibernate.hbm2ddl.auto", "none"));
        factory.afterPropertiesSet();
        var emf = factory.getObject();
        assertNotNull(emf);
        try (var em = emf.createEntityManager()) {
            var repositories = new JpaRepositoryFactory(em);
            assertNotNull(repositories.getRepository(UserRepository.class));
            assertNotNull(repositories.getRepository(SavedPlaceRepository.class));
            assertNotNull(repositories.getRepository(PlaceRepository.class));
            assertNotNull(repositories.getRepository(RouteWaypointRepository.class));
            assertNotNull(repositories.getRepository(RouteRepository.class));
            assertNotNull(repositories.getRepository(SavedRouteRepository.class));
            assertNotNull(repositories.getRepository(CommentRepository.class));
            assertNotNull(repositories.getRepository(PublicationRepository.class));
        } finally { factory.destroy(); }
    }
}
