package gal.usc.etse.es.motorhome.service;

import gal.usc.etse.es.motorhome.exception.*;
import gal.usc.etse.es.motorhome.model.dto.*;
import gal.usc.etse.es.motorhome.model.entity.*;
import gal.usc.etse.es.motorhome.repository.*;
import org.springframework.data.domain.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@Service
@PreAuthorize("isAuthenticated()")
@Transactional(readOnly = true)
public class PlaceService {
    private final PlaceRepository places;
    private final SavedPlaceRepository savedPlaces;
    private final RouteWaypointRepository waypoints;
    private final RouteRepository routes;
    private final UserRepository users;
    private final JdbcTemplate jdbc;

    public PlaceService(PlaceRepository places, SavedPlaceRepository savedPlaces,
            RouteWaypointRepository waypoints, RouteRepository routes, UserRepository users, JdbcTemplate jdbc) {
        this.places = places; this.savedPlaces = savedPlaces; this.waypoints = waypoints;
        this.routes = routes; this.users = users; this.jdbc = jdbc;
    }

    public Page<PlaceResponse> list(Pageable pageable) {
        return savedPlaces.findVisible(ResourceAccess.username(), pageable).map(PlaceResponse::from);
    }
    public Page<PlaceResponse> list(Set<PlaceType> types, Pageable pageable) {
        if (types == null) return list(pageable);
        if (types.isEmpty()) return Page.empty(pageable);
        return savedPlaces.findVisibleByTypes(ResourceAccess.username(), types, pageable).map(PlaceResponse::from);
    }
    public PlaceResponse findById(Long id) { return PlaceResponse.from(requireVisible(id)); }

    @Transactional
    public PlaceResponse create(PlaceRequest request) {
        // Serializa búsquedas e inserciones para evitar duplicados también entre peticiones simultáneas.
        jdbc.execute("LOCK TABLE places IN SHARE ROW EXCLUSIVE MODE");
        Place place = resolveLocation(request.latitude(), request.longitude());
        Optional<SavedPlace> existing = request.type() == PlaceType.PUBLIC_POI
                ? savedPlaces.findFirstByPlaceIdAndType(place.getId(), request.type())
                : savedPlaces.findFirstByPlaceIdAndOwnerUsernameAndType(place.getId(), ResourceAccess.username(), request.type());
        if (existing.isPresent()) return PlaceResponse.from(existing.get());
        SavedPlace saved = new SavedPlace();
        saved.setPlace(place);
        saved.setOwner(users.findById(ResourceAccess.username()).orElseThrow(() -> new ResourceNotFoundException("El usuario no existe")));
        saved.setType(request.type()); saved.setName(request.name()); saved.setDescription(request.description());
        return PlaceResponse.from(savedPlaces.save(saved));
    }

    @Transactional
    public PlaceResponse update(Long id, PlaceRequest request) {
        jdbc.execute("LOCK TABLE places IN SHARE ROW EXCLUSIVE MODE");
        SavedPlace saved = requireVisible(id);
        if (saved.getType() == PlaceType.PUBLIC_POI) throw new AccessDeniedException("Los puntos de interés públicos son inmutables");
        ResourceAccess.requireOwner(saved.getOwner().getUsername());
        Place place = resolveLocation(request.latitude(), request.longitude());
        boolean locationChanged = !place.getId().equals(saved.getPlace().getId());
        boolean typeChanged = request.type() != saved.getType();
        if (locationChanged || typeChanged) {
            Optional<SavedPlace> existing = request.type() == PlaceType.PUBLIC_POI
                    ? savedPlaces.findFirstByPlaceIdAndType(place.getId(), request.type())
                    : savedPlaces.findFirstByPlaceIdAndOwnerUsernameAndType(place.getId(), ResourceAccess.username(), request.type());
            existing.filter(other -> !other.getId().equals(id)).ifPresent(other -> {
                throw new ResourceConflictException("Ya existe un lugar de ese tipo en esta ubicación");
            });
            // El tipo cambia también cómo Valhalla interpreta una parada o un punto de paso.
            // Mismo orden de bloqueo que al añadir puntos: lugares y después rutas.
            waypoints.findBySavedPlaceId(id).stream().map(w -> w.getRoute().getId()).distinct().sorted()
                    .forEach(routeId -> routes.findForUpdate(routeId).ifPresent(Route::invalidateCalculation));
        }
        saved.setPlace(place); saved.setType(request.type());
        saved.setName(request.name()); saved.setDescription(request.description());
        return PlaceResponse.from(saved);
    }

    @Transactional
    public void delete(Long id) {
        jdbc.execute("LOCK TABLE places IN SHARE ROW EXCLUSIVE MODE");
        SavedPlace saved = requireVisible(id);
        if (saved.getType() == PlaceType.PUBLIC_POI) throw new AccessDeniedException("Los puntos de interés públicos son inmutables");
        ResourceAccess.requireOwner(saved.getOwner().getUsername());
        if (waypoints.existsBySavedPlaceId(id)) throw new ResourceConflictException("Quita el lugar de sus rutas antes de borrarlo");
        savedPlaces.delete(saved);
    }

    SavedPlace requireVisible(Long id) {
        SavedPlace saved = savedPlaces.findById(id).orElseThrow(() -> new ResourceNotFoundException("El lugar no existe"));
        if (saved.getType() != PlaceType.PUBLIC_POI && !saved.getOwner().getUsername().equals(ResourceAccess.username()))
            throw new ResourceNotFoundException("El lugar no existe");
        return saved;
    }

    private Place resolveLocation(double latitude, double longitude) {
        return places.findNearby(latitude, longitude).orElseGet(() -> places.saveAndFlush(new Place(latitude, longitude)));
    }
}
