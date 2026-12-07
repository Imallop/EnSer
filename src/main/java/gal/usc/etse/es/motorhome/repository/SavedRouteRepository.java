package gal.usc.etse.es.motorhome.repository;

import gal.usc.etse.es.motorhome.model.entity.SavedRoute;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SavedRouteRepository extends JpaRepository<SavedRoute, Long> {
    Optional<SavedRoute> findByUserUsernameAndRouteId(String username, Long routeId);

    @Query("select s from SavedRoute s where s.user.username = :username and "
            + "(s.route.privateRoute is null or s.route.privateRoute = false or s.route.owner.username = :username) "
            + "order by s.savedAt desc")
    Page<SavedRoute> findVisibleByUserUsername(@Param("username") String username, Pageable pageable);

    void deleteByUserUsernameAndRouteId(String username, Long routeId);

    void deleteByRouteId(Long routeId);
}
