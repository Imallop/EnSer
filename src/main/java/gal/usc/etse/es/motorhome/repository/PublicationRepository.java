package gal.usc.etse.es.motorhome.repository;

import java.util.List;

import gal.usc.etse.es.motorhome.model.entity.Publication;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PublicationRepository extends JpaRepository<Publication, Long> {
    org.springframework.data.domain.Page<Publication> findByRouteId(Long routeId, org.springframework.data.domain.Pageable pageable);
    org.springframework.data.domain.Page<Publication> findByAuthorUsername(String username, org.springframework.data.domain.Pageable pageable);
    boolean existsByRouteId(Long routeId);
    List<Publication> findByRouteId(Long routeId);

}
