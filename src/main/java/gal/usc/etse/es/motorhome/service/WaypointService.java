package gal.usc.etse.es.motorhome.service;

import org.springframework.security.access.prepost.PreAuthorize;

import gal.usc.etse.es.motorhome.exception.ResourceNotFoundException;
import gal.usc.etse.es.motorhome.model.dto.WaypointRequest;
import gal.usc.etse.es.motorhome.model.dto.WaypointResponse;
import gal.usc.etse.es.motorhome.model.entity.Route;
import gal.usc.etse.es.motorhome.model.entity.Waypoint;
import gal.usc.etse.es.motorhome.repository.RouteRepository;
import gal.usc.etse.es.motorhome.repository.WaypointRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@PreAuthorize("isAuthenticated()")
@Transactional(readOnly = true)
public class WaypointService {
    private final WaypointRepository waypoints;
    private final RouteRepository routes;

    public WaypointService(WaypointRepository waypoints, RouteRepository routes) {
        this.waypoints = waypoints;
        this.routes = routes;
    }

    @Transactional
    public WaypointResponse create(@NotNull @Valid WaypointRequest request) {
        Route route = requireRoute(request.routeId());
        ResourceAccess.requireOwner(route.getOwner().getUsername());

        Waypoint waypoint = new Waypoint(
                route,
                request.name(),
                request.latitude(),
                request.longitude(),
                request.description());

        return WaypointResponse.from(waypoints.save(waypoint));
    }

    public WaypointResponse findById(@NotNull Long id) {
        return WaypointResponse.from(requireWaypoint(id));
    }

    public Page<WaypointResponse> list(Pageable pageable) {
        return waypoints.findVisible(ResourceAccess.username(), pageable).map(WaypointResponse::from);
    }

    @Transactional
    public WaypointResponse update(@NotNull Long id, @NotNull @Valid WaypointRequest request) {
        Waypoint waypoint = requireWaypoint(id);
        ResourceAccess.requireOwner(waypoint.getRoute().getOwner().getUsername());
        Route destination = requireRoute(request.routeId());
        ResourceAccess.requireOwner(destination.getOwner().getUsername());
        waypoint.setRoute(destination);
        waypoint.setName(request.name());
        waypoint.setLatitude(request.latitude());
        waypoint.setLongitude(request.longitude());
        waypoint.setDescription(request.description());
        return WaypointResponse.from(waypoints.save(waypoint));
    }

    @Transactional
    public void delete(@NotNull Long id) {
        Waypoint waypoint = requireWaypoint(id);
        ResourceAccess.requireOwner(waypoint.getRoute().getOwner().getUsername());
        waypoints.delete(waypoint);
    }

    private void checkVisibility(Route route) {
        if (Boolean.TRUE.equals(route.getPrivateRoute()) && !route.getOwner().getUsername().equals(ResourceAccess.username())) {
            throw new ResourceNotFoundException("La ruta no existe");
        }
    }

    private Route requireRoute(Long routeId) {
        Route route = routes.findById(routeId)
                .orElseThrow(() -> new ResourceNotFoundException("La ruta del waypoint no existe"));
        checkVisibility(route);
        return route;
    }

    private Waypoint requireWaypoint(Long id) {
        Waypoint waypoint = waypoints.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("El waypoint no existe"));
        checkVisibility(waypoint.getRoute());
        return waypoint;
    }
}
