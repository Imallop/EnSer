package gal.usc.etse.es.motorhome.service;

import gal.usc.etse.es.motorhome.exception.ResourceConflictException;
import gal.usc.etse.es.motorhome.exception.ResourceNotFoundException;
import gal.usc.etse.es.motorhome.model.dto.PublicationRequest;
import gal.usc.etse.es.motorhome.model.dto.PublicationResponse;
import gal.usc.etse.es.motorhome.model.entity.Motorbike;
import gal.usc.etse.es.motorhome.model.entity.Publication;
import gal.usc.etse.es.motorhome.model.entity.Route;
import gal.usc.etse.es.motorhome.model.entity.User;
import gal.usc.etse.es.motorhome.repository.MotorbikeRepository;
import gal.usc.etse.es.motorhome.repository.PublicationRepository;
import gal.usc.etse.es.motorhome.repository.RouteRepository;
import gal.usc.etse.es.motorhome.repository.SavedPublicationRepository;
import gal.usc.etse.es.motorhome.repository.UserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@PreAuthorize("isAuthenticated()")
@Transactional(readOnly = true)
public class PublicationService {
    private final PublicationRepository publications;
    private final UserRepository users;
    private final RouteRepository routes;
    private final MotorbikeRepository motorbikes;
    private final SavedPublicationRepository savedPublications;

    public PublicationService(PublicationRepository publications, UserRepository users, RouteRepository routes,
            MotorbikeRepository motorbikes, SavedPublicationRepository savedPublications) {
        this.publications = publications;
        this.users = users;
        this.routes = routes;
        this.motorbikes = motorbikes;
        this.savedPublications = savedPublications;
    }

    @Transactional
    public PublicationResponse create(@NotNull @Valid PublicationRequest request) {
        PhotoValidation.validate(request.photo());
        Publication publication = new Publication();
        publication.setAuthor(requireAuthor(ResourceAccess.username()));
        publication.setCreatedAt(LocalDateTime.now());
        applyRequest(publication, request);
        return PublicationResponse.from(publications.save(publication));
    }

    public PublicationResponse findById(@NotNull Long id) {
        return PublicationResponse.from(requirePublication(id));
    }

    public Page<PublicationResponse> list(Pageable pageable) {
        return publications.findAll(pageable).map(PublicationResponse::from);
    }

    @Transactional
    public PublicationResponse update(@NotNull Long id, @NotNull @Valid PublicationRequest request) {
        Publication publication = requirePublication(id);
        ResourceAccess.requireOwner(publication.getAuthor().getUsername());
        PhotoValidation.validate(request.photo());
        applyRequest(publication, request);
        return PublicationResponse.from(publications.save(publication));
    }

    private void applyRequest(Publication publication, PublicationRequest request) {
        publication.setRoute(request.routeId() != null ? requireRoute(request.routeId()) : null);
        publication.setTitle(request.title());
        publication.setContent(request.content());
        publication.setPhoto(request.photo());
        publication.setMotorbike(request.motorbikeId() == null ? null : requireMotorbike(request.motorbikeId()));
    }

    @Transactional
    public void delete(@NotNull Long id) {
        Publication publication = requirePublication(id);
        ResourceAccess.requireOwner(publication.getAuthor().getUsername());
        savedPublications.deleteByPublicationId(id);
        publications.delete(publication);
    }

    private Motorbike requireMotorbike(Long id) {
        var motorbike = motorbikes.findForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("La moto no existe"));
        ResourceAccess.requireOwner(motorbike.getOwner().getUsername());
        return motorbike;
    }

    private User requireAuthor(String username) {
        return users.findById(username)
                .orElseThrow(() -> new ResourceNotFoundException("El autor no existe"));
    }

    private Route requireRoute(Long routeId) {
        Route route = routes.findForUpdate(routeId)
                .orElseThrow(() -> new ResourceNotFoundException("La ruta no existe"));
        ResourceAccess.requireOwner(route.getOwner().getUsername());
        if (Boolean.TRUE.equals(route.getPrivateRoute())) {
            throw new ResourceConflictException("Solo se puede publicar una ruta pública");
        }
        return route;
    }

    private Publication requirePublication(Long id) {
        return publications.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("La publicación no existe"));
    }
}
