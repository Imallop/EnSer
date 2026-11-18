package gal.usc.etse.es.motorhome.repository;

import gal.usc.etse.es.motorhome.model.entity.RouteWaypoint;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface RouteWaypointRepository extends JpaRepository<RouteWaypoint, Long> {
    List<RouteWaypoint> findByRouteIdOrderByPositionAsc(Long routeId);
    List<RouteWaypoint> findBySavedPlaceId(Long savedPlaceId);
    boolean existsBySavedPlaceId(Long savedPlaceId);
}
