package gal.usc.etse.es.motorhome.repository;

import gal.usc.etse.es.motorhome.model.entity.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.*;
import java.util.Optional;
import java.util.Set;

public interface SavedPlaceRepository extends JpaRepository<SavedPlace, Long> {
    @Query("select p from SavedPlace p where p.type = gal.usc.etse.es.motorhome.model.entity.PlaceType.PUBLIC_POI or p.owner.username = :username")
    Page<SavedPlace> findVisible(@Param("username") String username, Pageable pageable);
    @Query("select p from SavedPlace p where p.type in :types and (p.type = gal.usc.etse.es.motorhome.model.entity.PlaceType.PUBLIC_POI or p.owner.username = :username)")
    Page<SavedPlace> findVisibleByTypes(@Param("username") String username, @Param("types") Set<PlaceType> types, Pageable pageable);
    Optional<SavedPlace> findFirstByPlaceIdAndType(Long placeId, PlaceType type);
    Optional<SavedPlace> findFirstByPlaceIdAndOwnerUsernameAndType(Long placeId, String username, PlaceType type);
}
