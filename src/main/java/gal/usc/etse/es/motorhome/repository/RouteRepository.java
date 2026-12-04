package gal.usc.etse.es.motorhome.repository;

import gal.usc.etse.es.motorhome.model.entity.Route;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RouteRepository extends JpaRepository<Route, Long> {
    @Query("select r from Route r where r.owner in (select f from User u join u.following f where u.username = :viewer) and (r.privateRoute is null or r.privateRoute = false)")
    Page<Route> findFollowing(@Param("viewer") String viewer, Pageable pageable);

    @Query("select r from Route r where r.owner.username = :owner and (r.privateRoute is null or r.privateRoute = false or r.owner.username = :viewer)")
    Page<Route> findByOwnerVisible(@Param("owner") String owner, @Param("viewer") String viewer, Pageable pageable);

    @Query("select r from Route r where (r.privateRoute is null or r.privateRoute = false or r.owner.username = :username) and lower(r.name) like lower(concat('%', :query, '%'))")
    Page<Route> searchVisible(@Param("username") String username, @Param("query") String query, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Route r where r.id = :id")
    Optional<Route> findForUpdate(@Param("id") Long id);

    @Query("select r from Route r where r.privateRoute is null or r.privateRoute = false or r.owner.username = :username")
    Page<Route> findVisible(@Param("username") String username, Pageable pageable);

}
