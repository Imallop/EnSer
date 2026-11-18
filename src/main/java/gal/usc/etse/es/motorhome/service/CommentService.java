package gal.usc.etse.es.motorhome.service;

import gal.usc.etse.es.motorhome.exception.ResourceConflictException;
import org.springframework.security.access.prepost.PreAuthorize;

import gal.usc.etse.es.motorhome.exception.ResourceNotFoundException;
import gal.usc.etse.es.motorhome.model.dto.CommentRequest;
import gal.usc.etse.es.motorhome.model.dto.CommentResponse;
import gal.usc.etse.es.motorhome.model.entity.Comment;
import gal.usc.etse.es.motorhome.model.entity.Publication;
import gal.usc.etse.es.motorhome.model.entity.User;
import gal.usc.etse.es.motorhome.repository.CommentRepository;
import gal.usc.etse.es.motorhome.repository.PublicationRepository;
import gal.usc.etse.es.motorhome.repository.UserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;

@Service
@Validated
@PreAuthorize("isAuthenticated()")
@Transactional(readOnly = true)
public class CommentService {
    private final CommentRepository comments;
    private final UserRepository users;
    private final PublicationRepository publications;

    public CommentService(CommentRepository comments, UserRepository users, PublicationRepository publications) {
        this.comments = comments;
        this.users = users;
        this.publications = publications;
    }

    @Transactional
    public CommentResponse create(@NotNull @Valid CommentRequest request) {
        User author = requireAuthor(ResourceAccess.username());
        Publication publication = requirePublication(request.publicationId());

        Comment comment = new Comment(
                author,
                publication,
                request.content(),
                LocalDateTime.now());

        return CommentResponse.from(comments.save(comment));
    }

    public CommentResponse findById(@NotNull Long id) {
        return CommentResponse.from(requireComment(id));
    }

    public Page<CommentResponse> list(Pageable pageable) {
        return comments.findAll(pageable).map(CommentResponse::from);
    }

    public Page<CommentResponse> listByPublication(Long publicationId, Pageable pageable) {
        requirePublication(publicationId);
        return comments.findByPublicationId(publicationId, pageable).map(CommentResponse::from);
    }

    @Transactional
    public CommentResponse update(@NotNull Long id, @NotNull @Valid CommentRequest request) {
        Comment comment = requireComment(id);
        ResourceAccess.requireOwner(comment.getAuthor().getUsername());
        if (!comment.getPublication().getId().equals(request.publicationId())) {
            throw new ResourceConflictException("No se puede mover un comentario a otra publicación");
        }
        comment.setContent(request.content());
        return CommentResponse.from(comments.save(comment));
    }

    @Transactional
    public void delete(@NotNull Long id) {
        Comment comment = requireComment(id);
        if (!ResourceAccess.username().equals(comment.getAuthor().getUsername())) {
            ResourceAccess.requireOwner(comment.getPublication().getAuthor().getUsername());
        }
        comments.delete(comment);
    }

    private User requireAuthor(String username) {
        return users.findById(username)
                .orElseThrow(() -> new ResourceNotFoundException("El autor del comentario no existe"));
    }

    private Publication requirePublication(Long publicationId) {
        return publications.findById(publicationId)
                .orElseThrow(() -> new ResourceNotFoundException("La publicación del comentario no existe"));
    }

    private Comment requireComment(Long id) {
        return comments.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("El comentario no existe"));
    }
}
