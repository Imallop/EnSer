package gal.usc.etse.es.motorhome.service;

import gal.usc.etse.es.motorhome.exception.*;
import gal.usc.etse.es.motorhome.model.dto.*;
import gal.usc.etse.es.motorhome.model.entity.*;
import gal.usc.etse.es.motorhome.repository.*;
import org.junit.jupiter.api.*;
import org.springframework.data.domain.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SecurityRulesTest {
    final UserRepository users = mock(UserRepository.class);
    final RouteRepository routes = mock(RouteRepository.class);
    final PublicationRepository publications = mock(PublicationRepository.class);
    final SavedRouteRepository savedRoutes = mock(SavedRouteRepository.class);
    final CommentRepository comments = mock(CommentRepository.class);
    final RouteWaypointRepository waypoints = mock(RouteWaypointRepository.class);
    final PlaceService places = mock(PlaceService.class);
    final RouteService routeService = new RouteService(routes, users, publications, savedRoutes, mock(ValhallaService.class), new tools.jackson.databind.ObjectMapper());
    final PublicationService publicationService = new PublicationService(publications, users, routes,
            mock(gal.usc.etse.es.motorhome.repository.MotorbikeRepository.class), mock(SavedPublicationRepository.class));
    final CommentService commentService = new CommentService(comments, users, publications);
    final RouteWaypointService waypointService = new RouteWaypointService(routes, waypoints, places, mock(org.springframework.jdbc.core.JdbcTemplate.class));
    final gal.usc.etse.es.motorhome.model.entity.User ana = new gal.usc.etse.es.motorhome.model.entity.User("ana", "hash", "Ana", "ana@example.test");
    final gal.usc.etse.es.motorhome.model.entity.User bruno = new gal.usc.etse.es.motorhome.model.entity.User("bruno", "hash", "Bruno", "bruno@example.test");
    Route route;
    Publication publication;
    Comment comment;
    RouteWaypoint waypoint;

    @BeforeEach void setup() {
        SecurityContextHolder.getContext().setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated("ana", null, List.of()));
        route = new Route(bruno, "Ruta", "Descripción", 10.0, LocalDateTime.now()); route.setId(1L);
        publication = new Publication(bruno, route, "Título", "Texto", null, LocalDateTime.now()); publication.setId(2L);
        comment = new Comment(bruno, publication, "Texto", LocalDateTime.now()); comment.setId(3L);
        SavedPlace saved = new SavedPlace(); saved.setId(5L); saved.setPlace(new Place(42.0, -8.0));
        saved.setType(PlaceType.PASS_THROUGH); saved.setOwner(bruno); saved.setName("Punto");
        waypoint = new RouteWaypoint(); waypoint.setRoute(route); waypoint.setSavedPlace(saved);
        waypoint.setPosition(0); waypoint.setId(4L);
        when(users.findById("ana")).thenReturn(Optional.of(ana));
        when(routes.findById(1L)).thenReturn(Optional.of(route));
        when(routes.findForUpdate(1L)).thenReturn(Optional.of(route));
        when(publications.findById(2L)).thenReturn(Optional.of(publication));
        when(comments.findById(3L)).thenReturn(Optional.of(comment));
        when(waypoints.findByRouteIdOrderByPositionAsc(1L)).thenReturn(new ArrayList<>(List.of(waypoint)));
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void publicRoutesAreReadableButOnlyOwnerCanWrite() {
        assertEquals(1L, routeService.findById(1L).id());
        assertThrows(AccessDeniedException.class, () -> routeService.update(1L, new RouteRequest("Otra", null, false, null, null, null)));
        assertThrows(AccessDeniedException.class, () -> routeService.delete(1L));
        assertThrows(AccessDeniedException.class, () -> waypointService.update(1L, 4L, new RouteWaypointRequest(5L, 0)));
        assertThrows(AccessDeniedException.class, () -> waypointService.delete(1L, 4L));
        assertThrows(AccessDeniedException.class, () -> waypointService.create(1L, new RouteWaypointRequest(5L, 0)));
        verify(routes, never()).delete(any()); verify(waypoints, never()).save(any()); verify(waypoints, never()).delete(any());
    }
    @Test void privateRoutesAndWaypointsAreHiddenFromOtherUsers() {
        route.setPrivateRoute(true);
        assertThrows(ResourceNotFoundException.class, () -> routeService.findById(1L));
        assertThrows(ResourceNotFoundException.class, () -> waypointService.list(1L));
        route.setOwner(ana);
        assertTrue(routeService.findById(1L).privateRoute());
        assertEquals(4L, waypointService.list(1L).get(0).id());
    }
    @Test void listsFilterVisibilityBeforePagination() {
        var page = PageRequest.of(0, 10);
        when(routes.findVisible("ana", page)).thenReturn(Page.empty(page));
        assertEquals(0, routeService.list(page).getTotalElements());
        verify(routes).findVisible("ana", page);
    }
    @Test void publishingRequiresOwnPublicRoute() {
        var request = new PublicationRequest(1L, "Título", "Texto", null);
        assertThrows(AccessDeniedException.class, () -> publicationService.create(request));
        route.setOwner(ana); route.setPrivateRoute(true);
        assertThrows(ResourceConflictException.class, () -> publicationService.create(request));
        verify(publications, never()).save(any());
        route.setPrivateRoute(false);
        when(publications.save(any())).thenAnswer(i -> i.getArgument(0));
        assertEquals("ana", publicationService.create(request).authorUsername());
    }
    @Test void publishedRouteCannotBecomePrivate() {
        route.setOwner(ana); when(publications.existsByRouteId(1L)).thenReturn(true);
        assertThrows(ResourceConflictException.class, () -> routeService.update(1L, new RouteRequest("Ruta", null, true, null, null, null)));
        assertFalse(route.getPrivateRoute()); verify(routes, never()).save(any());
    }
    @Test void deletingRouteDetachesAndPreservesPublications() {
        route.setOwner(ana); when(publications.findByRouteId(1L)).thenReturn(List.of(publication));
        routeService.delete(1L);
        assertNull(publication.getRoute()); verify(routes).delete(route); verify(publications, never()).delete(any());
        verify(savedRoutes).deleteByRouteId(1L);
    }
    @Test void onlyAuthorCanEditAndDeletePublication() {
        assertThrows(AccessDeniedException.class, () -> publicationService.update(2L, new PublicationRequest(null, "Otra", "Texto", null)));
        assertThrows(AccessDeniedException.class, () -> publicationService.delete(2L));
        verify(publications, never()).save(any()); verify(publications, never()).delete(any());
        publication.setAuthor(ana); publicationService.delete(2L); verify(publications).delete(publication);
    }
    @Test void publicationOwnerCanDeleteButCannotEditOthersComment() {
        publication.setAuthor(ana);
        assertThrows(AccessDeniedException.class, () -> commentService.update(3L, new CommentRequest(2L, "Otro texto")));
        commentService.delete(3L); verify(comments).delete(comment); verify(comments, never()).save(any());
    }
    @Test void unrelatedUserCannotDeleteComment() {
        assertThrows(AccessDeniedException.class, () -> commentService.delete(3L));
        verify(comments, never()).delete(any());
    }
    @Test void commentAuthorCanEditAndDeleteButCannotMoveIt() {
        comment.setAuthor(ana);
        assertThrows(ResourceConflictException.class, () -> commentService.update(3L, new CommentRequest(99L, "Otro")));
        when(comments.save(comment)).thenReturn(comment);
        assertEquals("Editado", commentService.update(3L, new CommentRequest(2L, "Editado")).content());
        commentService.delete(3L); verify(comments).delete(comment);
    }
    @Test void emailLoginResolvesInternalUsername() {
        when(users.findByEmail("ana@example.test")).thenReturn(Optional.of(ana));
        var details = new UserService(users).loadUserByUsername("ana@example.test");
        assertEquals("ana", details.getUsername());
    }
}
