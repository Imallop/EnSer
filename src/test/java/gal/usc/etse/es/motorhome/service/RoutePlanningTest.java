package gal.usc.etse.es.motorhome.service;

import gal.usc.etse.es.motorhome.exception.*;
import gal.usc.etse.es.motorhome.model.dto.*;
import gal.usc.etse.es.motorhome.model.entity.*;
import gal.usc.etse.es.motorhome.repository.*;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RoutePlanningTest {
    final RouteRepository routes = mock(RouteRepository.class);
    final RouteWaypointRepository points = mock(RouteWaypointRepository.class);
    final PlaceRepository locations = mock(PlaceRepository.class);
    final SavedPlaceRepository saved = mock(SavedPlaceRepository.class);
    final UserRepository users = mock(UserRepository.class);
    final PublicationRepository publications = mock(PublicationRepository.class);
    final SavedRouteRepository savedRoutes = mock(SavedRouteRepository.class);
    final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    final PlaceService places = new PlaceService(locations, saved, points, routes, users, jdbc);
    final RouteWaypointService waypoints = new RouteWaypointService(routes, points, places, jdbc);
    final ValhallaService valhalla = mock(ValhallaService.class);
    final RouteService service = new RouteService(routes, users, publications, savedRoutes, valhalla, new ObjectMapper());
    final gal.usc.etse.es.motorhome.model.entity.User ana = new gal.usc.etse.es.motorhome.model.entity.User("ana", "hash", "Ana", "a@test.example");
    Route route;
    SavedPlace place;
    RouteWaypoint first;
    RouteWaypoint second;

    @Test void placeCategoryFilterKeepsViewerAndPagination() {
        var page=org.springframework.data.domain.PageRequest.of(0,12);
        for (var types : List.of(Set.of(PlaceType.PASS_THROUGH), Set.of(PlaceType.PRIVATE_POI, PlaceType.PUBLIC_POI))) {
            when(saved.findVisibleByTypes("ana",types,page)).thenReturn(org.springframework.data.domain.Page.empty());
            assertTrue(places.list(types,page).isEmpty());
            verify(saved).findVisibleByTypes("ana",types,page);
        }
        when(saved.findVisible("ana",page)).thenReturn(org.springframework.data.domain.Page.empty());
        assertTrue(places.list(null,page).isEmpty());
        verify(saved).findVisible("ana",page);
    }

    @BeforeEach void setUp() {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated("ana", null, List.of()));
        route = new Route(ana, "Ruta", null, 12.0, LocalDateTime.now()); route.setId(1L);
        route.setGeometry("old"); route.setDurationSeconds(100.0); route.setCalculatedAt(LocalDateTime.now());
        Place location = new Place(42.0, -8.0); location.setId(10L);
        place = new SavedPlace(); place.setId(20L); place.setPlace(location); place.setOwner(ana);
        place.setType(PlaceType.PRIVATE_POI); place.setName("Mi casa"); place.setDescription("Privado");
        first = point(30L, 0); second = point(31L, 1);
        route.setWaypoints(new ArrayList<>(List.of(first, second)));
        when(routes.save(any())).thenAnswer(i -> i.getArgument(0));
        when(routes.findById(1L)).thenReturn(Optional.of(route)); when(routes.findForUpdate(1L)).thenReturn(Optional.of(route));
        when(saved.findById(20L)).thenReturn(Optional.of(place));
        when(points.findByRouteIdOrderByPositionAsc(1L)).thenAnswer(i -> new ArrayList<>(route.getWaypoints()));
        when(users.findById("ana")).thenReturn(Optional.of(ana));
    }
    RouteWaypoint point(Long id, int position) {
        RouteWaypoint point = new RouteWaypoint(); point.setId(id); point.setRoute(route);
        point.setSavedPlace(place); point.setPosition(position); return point;
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void privateNamesAreRedactedInPublicRouteEvenInDetail() {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated("bruno", null, List.of()));
        var response = service.detail(1L).waypoints().get(0);
        assertNull(response.name()); assertNull(response.description()); assertNull(response.placeId()); assertNull(response.type());
        assertEquals(42.0, response.latitude());
        assertThrows(ResourceNotFoundException.class, () -> places.findById(20L));
    }
    @Test void publicPoiIsVisibleButCannotBeEditedOrDeletedEvenByCreator() {
        place.setType(PlaceType.PUBLIC_POI);
        assertEquals("Mi casa", places.findById(20L).name());
        var request = new PlaceRequest(42.0, -8.0, PlaceType.PUBLIC_POI, "Otro", null);
        assertThrows(org.springframework.security.access.AccessDeniedException.class, () -> places.update(20L, request));
        assertThrows(org.springframework.security.access.AccessDeniedException.class, () -> places.delete(20L));
    }
    @Test void nearbyLocationsAreReusedWithoutReusingOtherUsersPrivateMetadata() {
        when(locations.findNearby(42.00001, -8.0)).thenReturn(Optional.of(place.getPlace()));
        when(saved.save(any())).thenAnswer(i -> { SavedPlace p = i.getArgument(0); p.setId(21L); return p; });
        var response = places.create(new PlaceRequest(42.00001, -8.0, PlaceType.PASS_THROUGH, "Mi curva", null));
        assertEquals(10L, response.locationId()); assertEquals("Mi curva", response.name());
        verify(locations, never()).saveAndFlush(any());
        verify(saved).findFirstByPlaceIdAndOwnerUsernameAndType(10L, "ana", PlaceType.PASS_THROUGH);
    }
    @Test void createReusesOwnSavedPlaceForSameLocationAndType() {
        when(locations.findNearby(42.0, -8.0)).thenReturn(Optional.of(place.getPlace()));
        when(saved.findFirstByPlaceIdAndOwnerUsernameAndType(10L, "ana", PlaceType.PRIVATE_POI)).thenReturn(Optional.of(place));
        assertEquals(20L, places.create(new PlaceRequest(42.0, -8.0, PlaceType.PRIVATE_POI, "Nombre distinto", null)).id());
        verify(saved, never()).save(any());
    }
    @Test void movingOwnPlaceDoesNotMoveSharedCoordinatesAndInvalidatesRoutes() {
        Place other = new Place(43.0, -7.0); other.setId(11L);
        when(locations.findNearby(43.0, -7.0)).thenReturn(Optional.of(other));
        when(points.findBySavedPlaceId(20L)).thenReturn(List.of(first, second));
        places.update(20L, new PlaceRequest(43.0, -7.0, PlaceType.PRIVATE_POI, "Casa", null));
        assertEquals(11L, place.getPlace().getId()); assertNull(route.getGeometry());
        verify(locations, never()).save(any()); verify(routes, times(1)).findForUpdate(1L);
    }
    @Test void cannotDeletePlaceReferencedByRoute() {
        when(points.existsBySavedPlaceId(20L)).thenReturn(true);
        assertThrows(ResourceConflictException.class, () -> places.delete(20L)); verify(saved, never()).delete(any());
    }
    @Test void reorderRequiresAnExactPermutationAndInvalidatesGeometry() {
        assertThrows(BadRequestException.class, () -> waypoints.reorder(1L, new WaypointOrderRequest(List.of(30L, 30L))));
        assertThrows(BadRequestException.class, () -> waypoints.reorder(1L, new WaypointOrderRequest(List.of(30L, 99L))));
        var reordered = waypoints.reorder(1L, new WaypointOrderRequest(List.of(31L, 30L)));
        assertEquals(31L, reordered.get(0).id()); assertEquals(0, second.getPosition());
        assertNull(route.getCalculatedAt()); assertNull(route.getDistanceKm()); assertNull(route.getGeometry());
    }
    @Test void cannotModifyWaypointThroughAnotherRoute() {
        assertThrows(ResourceNotFoundException.class, () -> waypoints.update(1L, 99L, new RouteWaypointRequest(20L, 0)));
        verify(points, never()).saveAllAndFlush(any());
    }
    @Test void calculateStoresMetricsAndGeoJsonAndOptionsInvalidateIt() {
        var geometry = new RouteGeometryResponse("LineString", List.of(List.of(-8.0, 42.0), List.of(-7.9, 42.1)));
        when(valhalla.calculate(eq(route), anyList())).thenReturn(new RouteCalculationResponse(15, 120, geometry));
        assertTrue(service.calculate(1L).calculated()); assertEquals(geometry, service.geometry(1L));
        service.update(1L, new RouteRequest("Ruta", null, false, 0.0, 0.0, 0.0));
        assertThrows(ResourceConflictException.class, () -> service.geometry(1L)); assertNull(route.getDurationSeconds());
    }
    @Test void failedRecalculationDoesNotReplacePreviousSuccessfulResult() {
        when(valhalla.calculate(eq(route), anyList())).thenThrow(new RoutingException("No disponible"));
        assertThrows(RoutingException.class, () -> service.calculate(1L)); assertEquals("old", route.getGeometry());
    }
    @Test void replacingPointsValidatesEverythingBeforeDeletingExistingRoute() {
        assertThrows(ResourceNotFoundException.class, () -> waypoints.replace(1L, new WaypointListRequest(List.of(20L, 999L))));
        verify(points, never()).deleteAll(any());
        assertEquals("old", route.getGeometry());
    }
    @Test void replacingPointsKeepsOrderAndAllowsReturnToOrigin() {
        var response = waypoints.replace(1L, new WaypointListRequest(List.of(20L,20L,20L)));
        assertEquals(3,response.size()); assertEquals(0,response.get(0).position());assertEquals(2,response.get(2).position());
        assertNull(route.getGeometry()); verify(points).deleteAll(any()); verify(points).saveAllAndFlush(any());
    }
    @Test void replacingPointsRequiresOwnership() {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated("bruno",null,List.of()));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            () -> waypoints.replace(1L,new WaypointListRequest(List.of(20L))));
        verify(points,never()).deleteAll(any());
    }
    @Test void newPreferencesAreStoredReturnedAndInvalidateOldCalculation() {
        var result=service.update(1L,new RouteRequest("Ruta",null,false,.5,.5,0.0,1.0,0.0,0.0,0.0,90));
        assertEquals(1.0,result.useCurvature());assertEquals(90,result.topSpeed());assertEquals(0.0,result.useLivingStreets());
        assertFalse(result.calculated());assertNull(route.getGeometry());
    }
    @Test void ownerCanConvertPrivatePoiToPassThroughAndInvalidateRoute() {
        when(locations.findNearby(42.0,-8.0)).thenReturn(Optional.of(place.getPlace()));
        when(points.findBySavedPlaceId(20L)).thenReturn(List.of(first,second));
        var response=places.update(20L,new PlaceRequest(42.0,-8.0,PlaceType.PASS_THROUGH,"Mi paso",null));
        assertEquals(PlaceType.PASS_THROUGH,response.type());assertEquals(20L,response.id());
        assertNull(route.getGeometry());verify(routes,times(1)).findForUpdate(1L);
    }
    @Test void ownerCanPublishPrivatePoiButCannotMakeItPrivateAgain() {
        when(locations.findNearby(42.0,-8.0)).thenReturn(Optional.of(place.getPlace()));
        var response=places.update(20L,new PlaceRequest(42.0,-8.0,PlaceType.PUBLIC_POI,"Mirador",null));
        assertEquals(PlaceType.PUBLIC_POI,response.type());
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            ()->places.update(20L,new PlaceRequest(42.0,-8.0,PlaceType.PRIVATE_POI,"Privado",null)));
    }
    @Test void cannotConvertIntoDuplicatePublicPoi() {
        when(locations.findNearby(42.0,-8.0)).thenReturn(Optional.of(place.getPlace()));
        SavedPlace existing=new SavedPlace();existing.setId(99L);
        when(saved.findFirstByPlaceIdAndType(10L,PlaceType.PUBLIC_POI)).thenReturn(Optional.of(existing));
        assertThrows(ResourceConflictException.class,
            ()->places.update(20L,new PlaceRequest(42.0,-8.0,PlaceType.PUBLIC_POI,"Mirador",null)));
        assertEquals(PlaceType.PRIVATE_POI,place.getType());assertEquals("old",route.getGeometry());
    }
    @Test void savingUnchangedPointsPreservesIdsAndExistingCalculation() {
        var response=waypoints.replace(1L,new WaypointListRequest(List.of(20L,20L)));
        assertEquals(30L,response.get(0).id());assertEquals(31L,response.get(1).id());
        assertEquals("old",route.getGeometry());assertNotNull(route.getCalculatedAt());
        verify(points,never()).deleteAll(any());verify(points,never()).saveAllAndFlush(any());
    }
}
