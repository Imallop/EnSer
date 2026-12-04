package gal.usc.etse.es.motorhome.service;

import gal.usc.etse.es.motorhome.exception.*;
import gal.usc.etse.es.motorhome.model.dto.RouteCalculationResponse;
import gal.usc.etse.es.motorhome.model.dto.RouteGeometryResponse;
import gal.usc.etse.es.motorhome.model.entity.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.*;
import gal.usc.etse.es.motorhome.model.dto.RoutePreviewRequest.Point;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;

@Service
public class ValhallaService {
    private final HttpClient client;
    private final ObjectMapper mapper;
    private final URI endpoint;
    private final Duration timeout;
    private final int snapRadiusMeters;

    @org.springframework.beans.factory.annotation.Autowired
    public ValhallaService(ObjectMapper mapper,
            @Value("${motorhome.valhalla.base-url:http://localhost:8002}") String baseUrl,
            @Value("${motorhome.valhalla.timeout-seconds:20}") long timeoutSeconds,
            @Value("${motorhome.valhalla.snap-radius-meters:500}") int snapRadiusMeters) {
        this(mapper, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build(),
                URI.create(baseUrl.replaceAll("/+$", "") + "/route"), Duration.ofSeconds(timeoutSeconds),
                snapRadiusMeters);
    }

    ValhallaService(ObjectMapper mapper, HttpClient client, URI endpoint, Duration timeout) {
        this(mapper, client, endpoint, timeout, 500);
    }

    ValhallaService(ObjectMapper mapper, HttpClient client, URI endpoint, Duration timeout, int snapRadiusMeters) {
        if (snapRadiusMeters < 1 || snapRadiusMeters > 5000)
            throw new IllegalArgumentException("El radio de búsqueda debe estar entre 1 y 5000 metros");
        this.mapper = mapper;
        this.client = client;
        this.endpoint = endpoint;
        this.timeout = timeout;
        this.snapRadiusMeters = snapRadiusMeters;
    }

    public RouteCalculationResponse calculate(Route route, List<RouteWaypoint> waypoints) {
        return calculatePoints(route, waypoints.stream().map(waypoint -> {
            var saved = waypoint.getSavedPlace();
            return new Point(saved.getPlace().getLatitude(), saved.getPlace().getLongitude(),
                    saved.getType() != PlaceType.PASS_THROUGH);
        }).toList());
    }

    public RouteCalculationResponse calculatePoints(Route route, List<Point> waypoints) {
        if (waypoints.size() < 2)
            throw new ResourceConflictException("La ruta necesita al menos dos puntos");
        if (waypoints.size() > 500)
            throw new ResourceConflictException("La ruta admite como máximo 500 puntos");
        List<Map<String, Object>> locations = new ArrayList<>();
        Double previousLat = null;
        Double previousLon = null;
        for (int i = 0; i < waypoints.size(); i++) {
            Point waypoint = waypoints.get(i);
            Double latitude = waypoint.latitude();
            Double longitude = waypoint.longitude();
            validateCoordinate(latitude, longitude);
            double lat = latitude;
            double lon = longitude;
            if (previousLat != null && previousLon != null
                    && distanceMeters(previousLat, previousLon, lat, lon) < 1.0)
                throw new ResourceConflictException("La ruta contiene puntos consecutivos repetidos");
            previousLat = lat;
            previousLon = lon;
            String type = i == 0 || i == waypoints.size() - 1
                    || waypoint.stop()
                            ? "break"
                            : "through";
            // No se envían nombres ni descripciones personales al proveedor.
            locations.add(Map.of("lat", lat, "lon", lon, "type", type,
                    "radius", snapRadiusMeters));
        }
        Map<String, Object> preferences = Map.of(
                "use_highways", route.getUseHighways() == null ? 0.5 : route.getUseHighways(),
                "use_tolls", route.getUseTolls() == null ? 0.5 : route.getUseTolls(),
                "use_trails", route.getUseTrails() == null ? 0.0 : route.getUseTrails(),
                "use_curvature", route.getUseCurvature() == null ? 0.5 : route.getUseCurvature(),
                "use_living_streets", route.getUseLivingStreets() == null ? 0.1 : route.getUseLivingStreets(),
                "use_tracks", route.getUseTracks() == null ? 0.0 : route.getUseTracks(),
                "use_ferry", route.getUseFerry() == null ? 0.0 : route.getUseFerry(),
                "top_speed", route.getTopSpeed() == null ? 90 : route.getTopSpeed());
        Map<String, Object> payload = Map.of("locations", locations, "costing", "motorcycle",
                "costing_options", Map.of("motorcycle", preferences), "units", "kilometers",
                "format", "osrm", "shape_format", "geojson");
        HttpRequest request = HttpRequest.newBuilder(endpoint).timeout(timeout)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(payload))).build();
        try {
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            if (status == 400 || status == 404 || status == 422) {
                throw new ResourceConflictException(providerConflictDetail(response.body()));
            }
            if (status == 429 || status == 502 || status == 503 || status == 504)
                throw new RoutingException("Valhalla no está disponible temporalmente");
            if (status != 200)
                throw new RoutingException("Valhalla devolvió un error HTTP " + status);
            JsonNode json = mapper.readTree(response.body());
            JsonNode result = json.path("routes").path(0);
            JsonNode coordinates = result.path("geometry").path("coordinates");
            if (!result.path("distance").isNumber() || !result.path("duration").isNumber()
                    || !"LineString".equals(result.path("geometry").path("type").textValue())
                    || !coordinates.isArray() || coordinates.size() < 2)
                throw new RoutingException("Valhalla devolvió una respuesta de ruta no válida");
            List<List<Double>> points = new ArrayList<>();
            for (JsonNode coordinate : coordinates) {
                if (!coordinate.isArray() || coordinate.size() < 2 || !coordinate.path(0).isNumber()
                        || !coordinate.path(1).isNumber())
                    throw new RoutingException("Geometría de Valhalla no válida");
                double lon = coordinate.path(0).asDouble(), lat = coordinate.path(1).asDouble();
                if (!Double.isFinite(lon) || !Double.isFinite(lat) || lon < -180 || lon > 180 || lat < -90 || lat > 90)
                    throw new RoutingException("Coordenadas de Valhalla no válidas");
                points.add(List.of(lon, lat));
            }
            double distance = result.path("distance").asDouble(), duration = result.path("duration").asDouble();
            if (!Double.isFinite(distance) || !Double.isFinite(duration) || distance < 0 || duration < 0)
                throw new RoutingException("Resumen de Valhalla no válido");
            return new RouteCalculationResponse(distance / 1000.0, duration, new RouteGeometryResponse("LineString", points));
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new RoutingException("Se interrumpió el cálculo de la ruta");
        } catch (java.io.IOException error) {
            throw new RoutingException("No se pudo contactar con Valhalla");
        } catch (tools.jackson.core.JacksonException error) {
            throw new RoutingException("Valhalla devolvió JSON no válido");
        }
    }

    private void validateCoordinate(Double lat, Double lon) {
        if (lat == null || lon == null
                || !Double.isFinite(lat) || !Double.isFinite(lon)
                || lon < -180 || lon > 180 || lat < -90 || lat > 90)
            throw new ResourceConflictException("Coordenadas no válidas");
    }

    private double distanceMeters(double lat1, double lon1, double lat2, double lon2) {
        final int R = 6371000; // Radio de la Tierra en metros
        double phi1 = Math.toRadians(lat1);
        double phi2 = Math.toRadians(lat2);
        double deltaPhi = Math.toRadians(lat2 - lat1);
        double deltaLambda = Math.toRadians(lon2 - lon1);
        double a = Math.sin(deltaPhi / 2) * Math.sin(deltaPhi / 2)
                + Math.cos(phi1) * Math.cos(phi2) * Math.sin(deltaLambda / 2) * Math.sin(deltaLambda / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return R * c;
    }

    private String providerConflictDetail(String body) {
        try {
            JsonNode error = mapper.readTree(body);
            String message = error.path("error").isTextual() ? error.path("error").textValue() : "";
            if (message.isBlank())
                message = error.path("error").path("message").isTextual()
                        ? error.path("error").path("message").textValue()
                        : "";
            if (message.isBlank())
                message = error.path("message").isTextual()
                        ? error.path("message").textValue()
                        : "";
            if (!message.isBlank())
                return "Valhalla no puede calcular esta ruta: " + message;
        } catch (tools.jackson.core.JacksonException ignored) {
            // Se devuelve un mensaje controlado si el proveedor no devuelve JSON.
        }
        return "Valhalla no puede calcular una ruta para estos puntos y opciones";
    }
}
