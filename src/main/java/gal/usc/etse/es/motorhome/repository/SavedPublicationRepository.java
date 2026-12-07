package gal.usc.etse.es.motorhome.repository;

import gal.usc.etse.es.motorhome.model.entity.SavedPublication;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SavedPublicationRepository extends JpaRepository<SavedPublication, Long> {
    Optional<SavedPublication> findByUserUsernameAndPublicationId(String username, Long publicationId);

    Page<SavedPublication> findByUserUsernameOrderBySavedAtDesc(String username, Pageable pageable);

    void deleteByUserUsernameAndPublicationId(String username, Long publicationId);

    void deleteByPublicationId(Long publicationId);
}
