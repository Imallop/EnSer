package gal.usc.etse.es.motorhome.service;
import gal.usc.etse.es.motorhome.exception.RoutingException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import java.net.http.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
class AddressServiceTest {
    @Test void mapsCoordinatesCachesQueriesAndLimitsExternalCalls() throws Exception {
        HttpClient client=mock(HttpClient.class);HttpResponse<String> reply=mock(HttpResponse.class);
        when(reply.statusCode()).thenReturn(200);
        when(reply.body()).thenReturn("""
                {"features":[{"geometry":{"coordinates":[-8.5,42.8]},"properties":{"name":"Mirador","city":"Santiago"}}]}
                """);
        when(client.send(any(),any(HttpResponse.BodyHandler.class))).thenReturn(reply);
        var service=new AddressService(new ObjectMapper(),"https://example.test",client);
        var first=service.search("Mirador & Santiago");
        assertEquals(42.8,first.get(0).latitude());assertEquals(-8.5,first.get(0).longitude());
        assertEquals("Mirador, Santiago",first.get(0).name());assertSame(first,service.search("Mirador & Santiago"));
        var request=ArgumentCaptor.forClass(HttpRequest.class);verify(client,times(1)).send(request.capture(),any());
        assertTrue(request.getValue().uri().toString().contains("q=Mirador+%26+Santiago"));
        assertThrows(ResponseStatusException.class,()->service.search("Otra dirección"));
    }
    @Test void unavailableProviderReportsControlledError() throws Exception {
        HttpClient client=mock(HttpClient.class);when(client.send(any(),any())).thenThrow(new java.io.IOException());
        assertThrows(RoutingException.class,()->new AddressService(new ObjectMapper(),"https://example.test",client).search("Santiago"));
    }
    @Test void whitespaceOnlySearchDoesNotContactProvider() {
        var client=mock(HttpClient.class);
        assertThrows(gal.usc.etse.es.motorhome.exception.BadRequestException.class,
            ()->new AddressService(new ObjectMapper(),"https://example.test",client).search("   "));
        verifyNoInteractions(client);
    }
    @Test void malformedProviderResponseIsNotCachedAsAnEmptyResult() throws Exception {
        HttpClient client=mock(HttpClient.class);HttpResponse<String> reply=mock(HttpResponse.class);
        when(reply.statusCode()).thenReturn(200);when(reply.body()).thenReturn("{\"error\":\"unavailable\"}");
        when(client.send(any(),any(HttpResponse.BodyHandler.class))).thenReturn(reply);
        assertThrows(RoutingException.class,
            ()->new AddressService(new ObjectMapper(),"https://example.test",client).search("Santiago"));
    }
}
