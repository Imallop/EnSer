package gal.usc.etse.es.motorhome.service;

import gal.usc.etse.es.motorhome.exception.BadRequestException;
import gal.usc.etse.es.motorhome.exception.RoutingException;
import gal.usc.etse.es.motorhome.model.dto.AddressResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@PreAuthorize("isAuthenticated()")
public class AddressService {
    private final ObjectMapper mapper;
    private final String baseUrl;
    private final HttpClient client;
    private final Map<String, List<AddressResponse>> cache = new LinkedHashMap<>();
    private long lastRequest;

    @Autowired
    public AddressService(ObjectMapper mapper,
            @Value("${motorhome.geocoding.base-url:https://photon.komoot.io}") String baseUrl) {
        this(mapper, baseUrl, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
    }

    AddressService(ObjectMapper mapper, String baseUrl, HttpClient client) {
        this.mapper = mapper;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.client = client;
    }

    // Búsqueda explícita, caché acotada y como máximo una petición externa por segundo por instancia.
    public synchronized List<AddressResponse> search(String query) {
        String q = query.strip();
        if (q.length() < 3 || q.length() > 200) {
            throw new BadRequestException("La dirección debe tener entre 3 y 200 caracteres");
        }
        if (cache.containsKey(q)) {
            return cache.get(q);
        }
        long now = System.nanoTime();
        if (lastRequest != 0 && now - lastRequest < 1_000_000_000L) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Espera un segundo antes de buscar otra dirección");
        }
        lastRequest = now;
        var request = HttpRequest.newBuilder(URI.create(baseUrl + "/api/?limit=5&q="
                + URLEncoder.encode(q, StandardCharsets.UTF_8)))
                .timeout(Duration.ofSeconds(10))
                .header("User-Agent", "Motorhome-University-Project/1.0")
                .GET().build();
        try {
            var response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new RoutingException("El buscador de direcciones no está disponible");
            }
            JsonNode features = mapper.readTree(response.body()).path("features");
            if (!features.isArray()) {
                throw new RoutingException("El buscador devolvió una respuesta no válida");
            }
            List<AddressResponse> results = new ArrayList<>();
            for (JsonNode feature : features) {
                JsonNode props = feature.path("properties");
                JsonNode coords = feature.path("geometry").path("coordinates");
                if (!coords.path(0).isNumber() || !coords.path(1).isNumber()) continue;
                double lat = coords.path(1).asDouble();
                double lon = coords.path(0).asDouble();
                if (!Double.isFinite(lat) || !Double.isFinite(lon) || Math.abs(lat) > 90 || Math.abs(lon) > 180) continue;
                List<String> parts = new ArrayList<>();
                for (String field : List.of("name", "street", "housenumber", "city", "state", "country")) {
                    String part = props.path(field).asString("");
                    if (!part.isBlank() && !parts.contains(part)) parts.add(part);
                }
                results.add(new AddressResponse(String.join(", ", parts), lat, lon));
            }
            if (cache.size() >= 256) cache.remove(cache.keySet().iterator().next());
            List<AddressResponse> immutable = List.copyOf(results);
            cache.put(q, immutable);
            return immutable;
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new RoutingException("Búsqueda de dirección interrumpida");
        } catch (java.io.IOException | tools.jackson.core.JacksonException error) {
            throw new RoutingException("No se pudo consultar el buscador de direcciones");
        }
    }
}
