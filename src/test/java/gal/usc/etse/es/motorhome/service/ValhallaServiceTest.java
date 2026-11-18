package gal.usc.etse.es.motorhome.service;

import gal.usc.etse.es.motorhome.exception.*;
import gal.usc.etse.es.motorhome.model.entity.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ValhallaServiceTest {
    HttpClient client = mock(HttpClient.class);
    ObjectMapper mapper = new ObjectMapper();
    ValhallaService service = new ValhallaService(mapper, client, URI.create("http://valhalla.test/route"), Duration.ofSeconds(5));
    Route route = new Route();
    List<RouteWaypoint> points() {
        SavedPlace saved = new SavedPlace(); saved.setPlace(new Place(42.0, -8.0));
        saved.setType(PlaceType.PASS_THROUGH); saved.setName("Mi casa secreta");
        RouteWaypoint p = new RouteWaypoint(); p.setSavedPlace(saved);
        return List.of(p, p, p);
    }
    @SuppressWarnings("unchecked")
    void response(int status, String body) throws Exception {
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(status); when(response.body()).thenReturn(body);
        when(client.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);
    }
    @Test void parsesOsrmGeoJsonAndConvertsMetersToKm() throws Exception {
        response(200, """
          {"routes":[{"distance":1234,"duration":90,"geometry":{"type":"LineString","coordinates":[[-8,42],[-7,43]]}}]}
          """);
        var result = service.calculate(route, points()); assertEquals(1.234, result.distanceKm());
        assertEquals(90.0, result.durationSeconds()); assertEquals(List.of(-8.0,42.0), result.geometry().coordinates().get(0));
        var captor = org.mockito.ArgumentCaptor.forClass(HttpRequest.class);
        verify(client).send(captor.capture(), any());
        var request = captor.getValue(); assertEquals("POST", request.method());
        var bytes = new java.io.ByteArrayOutputStream();
        request.bodyPublisher().orElseThrow().subscribe(new java.util.concurrent.Flow.Subscriber<java.nio.ByteBuffer>() {
            public void onSubscribe(java.util.concurrent.Flow.Subscription subscription) { subscription.request(Long.MAX_VALUE); }
            public void onNext(java.nio.ByteBuffer buffer) { byte[] b = new byte[buffer.remaining()]; buffer.get(b); bytes.writeBytes(b); }
            public void onError(Throwable error) { throw new AssertionError(error); }
            public void onComplete() { }
        });
        String body = bytes.toString(java.nio.charset.StandardCharsets.UTF_8);
        assertFalse(body.contains("secreta"));
        var payload = mapper.readTree(body); assertEquals("motorcycle", payload.path("costing").asText());
        assertEquals("geojson", payload.path("shape_format").asText());
        assertEquals("through", payload.path("locations").path(1).path("type").asText());
        assertEquals("break", payload.path("locations").path(0).path("type").asText());
    }
    @Test void rejectsTooFewPointsBeforeCallingProvider() {
        assertThrows(ResourceConflictException.class, () -> service.calculate(route, List.of())); verifyNoInteractions(client);
    }
    @Test void missingProviderProducesControlledError() throws Exception {
        when(client.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenThrow(new java.io.IOException());
        assertThrows(RoutingException.class, () -> service.calculate(route, points()));
    }
    @Test void noRouteIsAConflict() throws Exception {
        response(400, "{}"); assertThrows(ResourceConflictException.class, () -> service.calculate(route, points()));
    }
    @Test void malformedOrIncompleteProviderResponseIsControlled() throws Exception {
        for (String body : List.of("not json", "{}", "{\"routes\":[{\"distance\":-1,\"duration\":2,\"geometry\":{}}]}")) {
            response(200, body); assertThrows(RoutingException.class, () -> service.calculate(route, points()));
        }
    }
}
