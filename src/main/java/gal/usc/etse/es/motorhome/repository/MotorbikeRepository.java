package gal.usc.etse.es.motorhome.repository;

import gal.usc.etse.es.motorhome.model.entity.Motorbike;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MotorbikeRepository extends JpaRepository<Motorbike, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Motorbike m where m.id = :id")
    Optional<Motorbike> findForUpdate(@Param("id") Long id);
    Page<Motorbike> findByOwnerUsername(String username, Pageable pageable);
}
