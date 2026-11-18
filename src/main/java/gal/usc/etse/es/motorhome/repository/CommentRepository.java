package gal.usc.etse.es.motorhome.repository;

import gal.usc.etse.es.motorhome.model.entity.Comment;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CommentRepository extends JpaRepository<Comment, Long> {
    org.springframework.data.domain.Page<Comment> findByPublicationId(Long publicationId, org.springframework.data.domain.Pageable pageable);
}
