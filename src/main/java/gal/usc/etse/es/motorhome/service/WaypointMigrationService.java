package gal.usc.etse.es.motorhome.service;

import gal.usc.etse.es.motorhome.model.entity.*;
import gal.usc.etse.es.motorhome.repository.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Migra el modelo anterior de forma atómica y conserva el orden anterior por id. */
@Service
public class WaypointMigrationService {
    private final JdbcTemplate jdbc;
    private final PlaceRepository places;
    private final SavedPlaceRepository savedPlaces;
    private final RouteWaypointRepository waypoints;
    private final RouteRepository routes;
    private final UserRepository users;
    public WaypointMigrationService(JdbcTemplate jdbc, PlaceRepository places, SavedPlaceRepository savedPlaces,
            RouteWaypointRepository waypoints, RouteRepository routes, UserRepository users) {
        this.jdbc = jdbc; this.places = places; this.savedPlaces = savedPlaces;
        this.waypoints = waypoints; this.routes = routes; this.users = users;
    }
    @Transactional
    public void migrate() {
        if (!Boolean.TRUE.equals(jdbc.queryForObject("SELECT to_regclass('public.waypoints') IS NOT NULL", Boolean.class))) return;
        jdbc.execute("LOCK TABLE places IN SHARE ROW EXCLUSIVE MODE");
        jdbc.execute("LOCK TABLE waypoints IN ACCESS EXCLUSIVE MODE");
        var legacy = jdbc.queryForList("SELECT w.*, r.owner_username FROM waypoints w JOIN routes r ON w.route_id = r.id ORDER BY w.route_id, w.id");
        Long currentRoute = null;
        int position = 0;
        for (var row : legacy) {
            Long routeId = ((Number) row.get("route_id")).longValue();
            Route route = routes.findById(routeId).orElseThrow();
            if (!routeId.equals(currentRoute)) {
                currentRoute = routeId;
                position = waypoints.findByRouteIdOrderByPositionAsc(routeId).size();
            }
            double lat = ((Number) row.get("latitude")).doubleValue();
            double lon = ((Number) row.get("longitude")).doubleValue();
            Place place = places.findNearby(lat, lon).orElseGet(() -> places.saveAndFlush(new Place(lat, lon)));
            // Una ficha por punto antiguo conserva todos sus nombres, incluso si coinciden las coordenadas.
            SavedPlace saved = new SavedPlace(); saved.setPlace(place);
            saved.setOwner(users.findById((String) row.get("owner_username")).orElseThrow());
            saved.setType(PlaceType.PASS_THROUGH); saved.setName((String) row.get("name"));
            saved.setDescription((String) row.get("description")); savedPlaces.save(saved);
            RouteWaypoint point = new RouteWaypoint(); point.setRoute(route); point.setSavedPlace(saved);
            point.setPosition(position++); waypoints.save(point); route.invalidateCalculation();
        }
        waypoints.flush();
        // Solo se vacía la tabla antigua después de copiar todo; cualquier fallo revierte la transacción.
        jdbc.update("DELETE FROM waypoints");
    }
}
