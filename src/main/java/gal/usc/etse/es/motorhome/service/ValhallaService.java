package gal.usc.etse.es.motorhome.service;

import gal.usc.etse.es.motorhome.exception.*;
import gal.usc.etse.es.motorhome.model.dto.RouteGeometryResponse;
import gal.usc.etse.es.motorhome.model.entity.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.*;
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

    @org.springframework.beans.factory.annotation.Autowired
    public ValhallaService(ObjectMapper mapper,
            @Value("${motorhome.valhalla.base-url:http://localhost:8002}") String baseUrl,
            @Value("${motorhome.valhalla.timeout-seconds:20}") long timeoutSeconds) {
        this(mapper, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build(),
                URI.create(baseUrl.replaceAll("/+$", "") + "/route"), Duration.ofSeconds(timeoutSeconds));
    }

    ValhallaService(ObjectMapper mapper, HttpClient client, URI endpoint, Duration timeout) {
        this.mapper = mapper; this.client = client; this.endpoint = endpoint; this.timeout = timeout;
    }

    public record Calculation(double distanceKm, double durationSeconds, RouteGeometryResponse geometry) { }

    public Calculation calculate(Route route, List<RouteWaypoint> waypoints) {
        if (waypoints.size() < 2) throw new ResourceConflictException("La ruta necesita al menos dos puntos");
        List<Map<String, Object>> locations = new ArrayList<>();
        for (int i = 0; i < waypoints.size(); i++) {
            RouteWaypoint waypoint = waypoints.get(i);
            Place place = waypoint.getSavedPlace().getPlace();
            String type = i == 0 || i == waypoints.size() - 1 || waypoint.getSavedPlace().getType() != PlaceType.PASS_THROUGH
                    ? "break" : "through";
            // No se envían nombres ni descripciones personales al proveedor.
            locations.add(Map.of("lat", place.getLatitude(), "lon", place.getLongitude(), "type", type));
        }
        Map<String, Object> preferences = Map.of(
                "use_highways", route.getUseHighways() == null ? 0.5 : route.getUseHighways(),
                "use_tolls", route.getUseTolls() == null ? 0.5 : route.getUseTolls(),
                "use_trails", route.getUseTrails() == null ? 0.0 : route.getUseTrails());
        Map<String, Object> payload = Map.of("locations", locations, "costing", "motorcycle",
                "costing_options", Map.of("motorcycle", preferences), "units", "kilometers",
                "format", "osrm", "shape_format", "geojson");
        HttpRequest request = HttpRequest.newBuilder(endpoint).timeout(timeout)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(payload))).build();
        try {
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 400 || response.statusCode() == 404 || response.statusCode() == 422)
                throw new ResourceConflictException("Valhalla no puede calcular una ruta para estos puntos y opciones");
            if (response.statusCode() != 200) throw new RoutingException("Valhalla no está disponible");
            JsonNode json = mapper.readTree(response.body());
            JsonNode result = json.path("routes").path(0);
            JsonNode coordinates = result.path("geometry").path("coordinates");
            if (!result.path("distance").isNumber() || !result.path("duration").isNumber()
                    || !"LineString".equals(result.path("geometry").path("type").asText())
                    || !coordinates.isArray() || coordinates.size() < 2)
                throw new RoutingException("Valhalla devolvió una respuesta de ruta no válida");
            List<List<Double>> points = new ArrayList<>();
            for (JsonNode coordinate : coordinates) {
                if (!coordinate.isArray() || coordinate.size() < 2 || !coordinate.path(0).isNumber()
                        || !coordinate.path(1).isNumber()) throw new RoutingException("Geometría de Valhalla no válida");
                double lon = coordinate.path(0).asDouble(), lat = coordinate.path(1).asDouble();
                if (!Double.isFinite(lon) || !Double.isFinite(lat) || lon < -180 || lon > 180 || lat < -90 || lat > 90)
                    throw new RoutingException("Coordenadas de Valhalla no válidas");
                points.add(List.of(lon, lat));
            }
            double distance = result.path("distance").asDouble(), duration = result.path("duration").asDouble();
            if (!Double.isFinite(distance) || !Double.isFinite(duration) || distance < 0 || duration < 0)
                throw new RoutingException("Resumen de Valhalla no válido");
            return new Calculation(distance / 1000.0, duration, new RouteGeometryResponse("LineString", points));
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new RoutingException("Se interrumpió el cálculo de la ruta");
        } catch (java.io.IOException error) {
            throw new RoutingException("No se pudo contactar con Valhalla");
        } catch (tools.jackson.core.JacksonException error) {
            throw new RoutingException("Valhalla devolvió JSON no válido");
        }
    }
}
