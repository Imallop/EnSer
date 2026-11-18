package gal.usc.etse.es.motorhome.repository;

import gal.usc.etse.es.motorhome.model.entity.Place;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

public interface PlaceRepository extends JpaRepository<Place, Long> {
    // Distancia esférica en metros; también funciona al cruzar el meridiano 180.
    @Query(value = """
        SELECT p.* FROM places p
        WHERE 6371000 * acos(least(1.0, greatest(-1.0,
          sin(radians(:lat)) * sin(radians(p.latitude)) +
          cos(radians(:lat)) * cos(radians(p.latitude)) * cos(radians(p.longitude - :lon))))) < 20
        ORDER BY 6371000 * acos(least(1.0, greatest(-1.0,
          sin(radians(:lat)) * sin(radians(p.latitude)) +
          cos(radians(:lat)) * cos(radians(p.latitude)) * cos(radians(p.longitude - :lon))))), p.id
        LIMIT 1
        """, nativeQuery = true)
    Optional<Place> findNearby(@Param("lat") double latitude, @Param("lon") double longitude);
}
