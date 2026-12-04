package gal.usc.etse.es.motorhome.repository;

import gal.usc.etse.es.motorhome.model.entity.Publication;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PublicationRepository extends JpaRepository<Publication, Long> {
    @Query("select r from Publication r where r.author in (select f from User u join u.following f where u.username = :viewer)")
    Page<Publication> findFollowing(@Param("viewer") String viewer, Pageable pageable);

    Page<Publication> findByRouteId(Long routeId, Pageable pageable);

    Page<Publication> findByAuthorUsername(String username, Pageable pageable);

    @Modifying
    @Query("update Publication p set p.motorbike = null where p.motorbike.id = :id")
    void detachMotorbike(@Param("id") Long id);

    boolean existsByRouteId(Long routeId);

    List<Publication> findByRouteId(Long routeId);

}
