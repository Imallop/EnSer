package gal.usc.etse.es.motorhome.service;

import gal.usc.etse.es.motorhome.model.entity.*;
import gal.usc.etse.es.motorhome.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import java.time.LocalDateTime;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class WaypointMigrationTest {
    JdbcTemplate jdbc = mock(JdbcTemplate.class);
    PlaceRepository places = mock(PlaceRepository.class);
    SavedPlaceRepository saved = mock(SavedPlaceRepository.class);
    RouteWaypointRepository points = mock(RouteWaypointRepository.class);
    RouteRepository routes = mock(RouteRepository.class);
    UserRepository users = mock(UserRepository.class);
    WaypointMigrationService migration = new WaypointMigrationService(jdbc, places, saved, points, routes, users);

    @Test void freshDatabaseNeedsNoMigration() {
        when(jdbc.queryForObject(anyString(), eq(Boolean.class))).thenReturn(false);
        migration.migrate(); verifyNoInteractions(places, saved, points, routes, users);
        verify(jdbc, never()).update(anyString());
    }
    @Test void existingCoordinatesAndNamesArePreservedAndOldRowsRemovedOnlyAfterFlush() {
        when(jdbc.queryForObject(anyString(), eq(Boolean.class))).thenReturn(true);
        Map<String,Object> row = Map.of("route_id",1L,"latitude",42.0,"longitude",-8.0,
                "owner_username","ana","name","Mi punto","description","Privado");
        when(jdbc.queryForList(anyString())).thenReturn(List.of(row));
        User owner = new User("ana","hash","Ana","a@test.example");
        Route route = new Route(owner,"Ruta",null,10.0,LocalDateTime.now()); route.setId(1L);
        Place location = new Place(42.0,-8.0); location.setId(2L);
        when(routes.findById(1L)).thenReturn(Optional.of(route));
        when(users.findById("ana")).thenReturn(Optional.of(owner));
        when(places.findNearby(42.0,-8.0)).thenReturn(Optional.of(location));
        migration.migrate();
        var captor = org.mockito.ArgumentCaptor.forClass(SavedPlace.class); verify(saved).save(captor.capture());
        assertEquals("Mi punto",captor.getValue().getName()); assertEquals(PlaceType.PASS_THROUGH,captor.getValue().getType());
        assertSame(location,captor.getValue().getPlace()); assertNull(route.getDistanceKm());
        var order = inOrder(points,jdbc); order.verify(points).flush(); order.verify(jdbc).update("DELETE FROM waypoints");
    }
    @Test void copyFailureDoesNotReachLegacyDelete() {
        when(jdbc.queryForObject(anyString(), eq(Boolean.class))).thenReturn(true);
        when(jdbc.queryForList(anyString())).thenThrow(new IllegalStateException("Error de lectura"));
        assertThrows(IllegalStateException.class,migration::migrate); verify(jdbc,never()).update(anyString());
    }
}
