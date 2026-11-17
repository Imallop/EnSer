package gal.usc.etse.es.motorhome.service;

import gal.usc.etse.es.motorhome.exception.ResourceConflictException;
import gal.usc.etse.es.motorhome.repository.PublicationRepository;
import org.springframework.security.access.prepost.PreAuthorize;

import gal.usc.etse.es.motorhome.exception.ResourceNotFoundException;
import gal.usc.etse.es.motorhome.model.dto.RouteRequest;
import gal.usc.etse.es.motorhome.model.dto.RouteResponse;
import gal.usc.etse.es.motorhome.model.entity.Route;
import gal.usc.etse.es.motorhome.model.entity.User;
import gal.usc.etse.es.motorhome.repository.RouteRepository;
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
public class RouteService {
    private final RouteRepository routes;
    private final UserRepository users;
    private final PublicationRepository publications;

    public RouteService(RouteRepository routes, UserRepository users, PublicationRepository publications) {
        this.routes = routes;
        this.users = users;
        this.publications = publications;
    }

    @Transactional
    public RouteResponse create(@NotNull @Valid RouteRequest request) {
        User owner = requireOwner(ResourceAccess.username());

        Route route = new Route(
                owner,
                request.name(),
                request.description(),
                request.distanceKm(),
                LocalDateTime.now());

        route.setPrivateRoute(request.privateRoute());
        return RouteResponse.from(routes.save(route));
    }

    public RouteResponse findById(@NotNull Long id) {
        return RouteResponse.from(requireRoute(id));
    }

    public Page<RouteResponse> list(Pageable pageable) {
        return routes.findVisible(ResourceAccess.username(), pageable).map(RouteResponse::from);
    }

    @Transactional
    public RouteResponse update(@NotNull Long id, @NotNull @Valid RouteRequest request) {
        Route route = requireRouteForUpdate(id);
        ResourceAccess.requireOwner(route.getOwner().getUsername());
        if (Boolean.TRUE.equals(request.privateRoute()) && publications.existsByRouteId(id)) {
            throw new ResourceConflictException("Una ruta con publicaciones no puede ser privada");
        }
        route.setName(request.name());
        route.setDescription(request.description());
        route.setDistanceKm(request.distanceKm());
        route.setPrivateRoute(request.privateRoute());
        return RouteResponse.from(routes.save(route));
    }

    @Transactional
    public void delete(@NotNull Long id) {
        Route route = requireRouteForUpdate(id);
        ResourceAccess.requireOwner(route.getOwner().getUsername());
        publications.findByRouteId(id).forEach(publication -> publication.setRoute(null));
        routes.delete(route);
    }

    private User requireOwner(String username) {
        return users.findById(username)
                .orElseThrow(() -> new ResourceNotFoundException("El propietario de la ruta no existe"));
    }

    private Route requireRouteForUpdate(Long id) {
        Route route = routes.findForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("La ruta no existe"));
        checkVisibility(route);
        return route;
    }

    private Route requireRoute(Long id) {
        Route route = routes.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("La ruta no existe"));
        checkVisibility(route);
        return route;
    }

    private void checkVisibility(Route route) {
        if (Boolean.TRUE.equals(route.getPrivateRoute()) && !route.getOwner().getUsername().equals(ResourceAccess.username())) {
            throw new ResourceNotFoundException("La ruta no existe");
        }
    }
}
