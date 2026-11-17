package gal.usc.etse.es.motorhome.repository;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Page;

import gal.usc.etse.es.motorhome.model.entity.Waypoint;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WaypointRepository extends JpaRepository<Waypoint, Long> {
    @Query("select w from Waypoint w where w.route.privateRoute is null or w.route.privateRoute = false or w.route.owner.username = :username")
    Page<Waypoint> findVisible(@Param("username") String username, Pageable pageable);

}
