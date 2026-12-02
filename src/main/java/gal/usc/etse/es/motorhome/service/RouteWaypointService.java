package gal.usc.etse.es.motorhome.service;

import gal.usc.etse.es.motorhome.exception.*;
import gal.usc.etse.es.motorhome.model.dto.*;
import gal.usc.etse.es.motorhome.model.entity.*;
import gal.usc.etse.es.motorhome.repository.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.*;

@Service
@PreAuthorize("isAuthenticated()")
@Transactional(readOnly = true)
public class RouteWaypointService {
    private final RouteRepository routes;
    private final RouteWaypointRepository waypoints;
    private final PlaceService places;
    private final JdbcTemplate jdbc;
    public RouteWaypointService(RouteRepository routes, RouteWaypointRepository waypoints, PlaceService places, JdbcTemplate jdbc) {
        this.routes = routes; this.waypoints = waypoints; this.places = places; this.jdbc = jdbc;
    }

    public List<RouteWaypointResponse> list(Long routeId) {
        requireRoute(routeId, false);
        return responses(waypoints.findByRouteIdOrderByPositionAsc(routeId));
    }

    public RouteWaypointResponse findById(Long routeId, Long waypointId) {
        requireRoute(routeId, false);
        return RouteWaypointResponse.from(requirePoint(waypoints.findByRouteIdOrderByPositionAsc(routeId), waypointId), ResourceAccess.username());
    }

    @Transactional
    public RouteWaypointResponse create(Long routeId, RouteWaypointRequest request) {
        jdbc.execute("LOCK TABLE places IN SHARE ROW EXCLUSIVE MODE");
        Route route = requireRoute(routeId, true);
        SavedPlace place = places.requireVisible(request.placeId());
        List<RouteWaypoint> points = waypoints.findByRouteIdOrderByPositionAsc(routeId);
        if (points.size() >= 500) throw new ResourceConflictException("La ruta admite como máximo 500 puntos");
        int position = request.position() == null ? points.size() : request.position();
        checkPosition(position, points.size());
        RouteWaypoint waypoint = new RouteWaypoint();
        waypoint.setRoute(route); waypoint.setSavedPlace(place);
        points.add(position, waypoint);
        saveOrder(points);
        route.invalidateCalculation();
        return RouteWaypointResponse.from(waypoint, ResourceAccess.username());
    }

    @Transactional
    public RouteWaypointResponse update(Long routeId, Long waypointId, RouteWaypointRequest request) {
        jdbc.execute("LOCK TABLE places IN SHARE ROW EXCLUSIVE MODE");
        Route route = requireRoute(routeId, true);
        List<RouteWaypoint> points = waypoints.findByRouteIdOrderByPositionAsc(routeId);
        RouteWaypoint waypoint = requirePoint(points, waypointId);
        SavedPlace saved = places.requireVisible(request.placeId());
        int position = request.position() == null ? waypoint.getPosition() : request.position();
        checkPosition(position, points.size() - 1);
        points.remove(waypoint); points.add(position, waypoint);
        waypoint.setSavedPlace(saved); saveOrder(points); route.invalidateCalculation();
        return RouteWaypointResponse.from(waypoint, ResourceAccess.username());
    }

    @Transactional
    public void delete(Long routeId, Long waypointId) {
        Route route = requireRoute(routeId, true);
        List<RouteWaypoint> points = waypoints.findByRouteIdOrderByPositionAsc(routeId);
        RouteWaypoint waypoint = requirePoint(points, waypointId);
        waypoints.delete(waypoint); waypoints.flush(); points.remove(waypoint);
        saveOrder(points); route.invalidateCalculation();
    }

    @Transactional
    public List<RouteWaypointResponse> reorder(Long routeId, WaypointOrderRequest request) {
        Route route = requireRoute(routeId, true);
        List<RouteWaypoint> points = waypoints.findByRouteIdOrderByPositionAsc(routeId);
        Set<Long> ids = new HashSet<>(request.waypointIds());
        if (ids.size() != points.size() || ids.size() != request.waypointIds().size()
                || !ids.equals(new HashSet<>(points.stream().map(RouteWaypoint::getId).toList())))
            throw new BadRequestException("Debes enviar todos los identificadores de puntos de la ruta una sola vez");
        Map<Long, RouteWaypoint> byId = new HashMap<>();
        points.forEach(point -> byId.put(point.getId(), point));
        List<RouteWaypoint> ordered = request.waypointIds().stream().map(byId::get).toList();
        saveOrder(ordered); route.invalidateCalculation();
        return responses(ordered);
    }

    @Transactional
    public List<RouteWaypointResponse> replace(Long routeId, WaypointListRequest request) {
        jdbc.execute("LOCK TABLE places IN SHARE ROW EXCLUSIVE MODE");
        Route route = requireRoute(routeId, true);
        // Validar todos los lugares antes de tocar los puntos existentes.
        List<SavedPlace> selected = request.placeIds().stream().map(places::requireVisible).toList();
        List<RouteWaypoint> previous = waypoints.findByRouteIdOrderByPositionAsc(routeId);
        if (previous.stream().map(point -> point.getSavedPlace().getId()).toList().equals(request.placeIds())) {
            return responses(previous);
        }
        waypoints.deleteAll(previous); waypoints.flush();
        List<RouteWaypoint> replacement = new ArrayList<>();
        for (SavedPlace saved : selected) {
            RouteWaypoint point = new RouteWaypoint();
            point.setRoute(route); point.setSavedPlace(saved); point.setPosition(replacement.size());
            replacement.add(point);
        }
        waypoints.saveAllAndFlush(replacement); route.invalidateCalculation();
        return responses(replacement);
    }

    // Posiciones negativas temporales evitan colisiones con la restricción UNIQUE al reordenar.
    private void saveOrder(List<RouteWaypoint> points) {
        for (int i = 0; i < points.size(); i++) points.get(i).setPosition(-i - 1);
        waypoints.saveAllAndFlush(points);
        for (int i = 0; i < points.size(); i++) points.get(i).setPosition(i);
        waypoints.saveAllAndFlush(points);
    }
    private void checkPosition(int position, int max) {
        if (position < 0 || position > max) throw new BadRequestException("Posición fuera del rango de la ruta");
    }
    private RouteWaypoint requirePoint(List<RouteWaypoint> points, Long id) {
        return points.stream().filter(p -> p.getId().equals(id)).findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("El punto no pertenece a esta ruta"));
    }
    private List<RouteWaypointResponse> responses(List<RouteWaypoint> points) {
        String viewer = ResourceAccess.username();
        return points.stream().map(p -> RouteWaypointResponse.from(p, viewer)).toList();
    }
    private Route requireRoute(Long id, boolean write) {
        Route route = (write ? routes.findForUpdate(id) : routes.findById(id))
                .orElseThrow(() -> new ResourceNotFoundException("La ruta no existe"));
        if (Boolean.TRUE.equals(route.getPrivateRoute()) && !route.getOwner().getUsername().equals(ResourceAccess.username()))
            throw new ResourceNotFoundException("La ruta no existe");
        if (write) ResourceAccess.requireOwner(route.getOwner().getUsername());
        return route;
    }
}
