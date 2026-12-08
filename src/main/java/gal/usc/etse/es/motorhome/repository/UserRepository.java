package gal.usc.etse.es.motorhome.repository;

import gal.usc.etse.es.motorhome.model.entity.User;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.jspecify.annotations.NullMarked;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

@NullMarked
public interface UserRepository extends JpaRepository<User, String> {
    Page<User> findByUsernameContainingIgnoreCaseOrNameContainingIgnoreCase(String username, String name, Pageable pageable);

    @Query("select f from User u join u.following f where u.username = :username")
    Page<User> findFollowingProfiles(@Param("username") String username, Pageable pageable);

    @Query("select u from User u join u.following f where f.username = :username")
    Page<User> findFollowerProfiles(@Param("username") String username, Pageable pageable);

    boolean existsByEmailIgnoreCase(String email);

    @Query("select count(u) from User u join u.following f where f.username = :username")
    long countFollowers(@Param("username") String username);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.username = :username")
    Optional<User> findForUpdate(@Param("username") String username);

    Optional<User> findByEmailIgnoreCase(String email);
}
