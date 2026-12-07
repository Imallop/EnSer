package gal.usc.etse.es.motorhome.service;

import gal.usc.etse.es.motorhome.model.dto.*;
import gal.usc.etse.es.motorhome.model.entity.Publication;
import gal.usc.etse.es.motorhome.model.entity.Route;
import gal.usc.etse.es.motorhome.model.entity.SavedPublication;
import gal.usc.etse.es.motorhome.model.entity.SavedRoute;
import gal.usc.etse.es.motorhome.model.entity.User;
import gal.usc.etse.es.motorhome.repository.*;
import gal.usc.etse.es.motorhome.exception.*;
import org.junit.jupiter.api.*;
import org.springframework.data.domain.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProfileServiceTest {
    final UserRepository users=mock(UserRepository.class);
    final PublicationRepository publications=mock(PublicationRepository.class);
    final RouteRepository routes=mock(RouteRepository.class);
    final MotorbikeRepository bikes=mock(MotorbikeRepository.class);
    final PasswordEncoder passwords=mock(PasswordEncoder.class);
    final RefreshTokenRepository tokens=mock(RefreshTokenRepository.class);
    final SavedPublicationRepository savedPublications=mock(SavedPublicationRepository.class);
    final SavedRouteRepository savedRoutes=mock(SavedRouteRepository.class);
    final ProfileService service=new ProfileService(users,publications,routes,bikes,passwords,tokens,savedPublications,savedRoutes);
    final User ana=new User("ana","hash","Ana","private@example.test");
    final Pageable page=PageRequest.of(0,12);
    @BeforeEach void setup(){
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated("ana",null,List.of()));
        when(users.findById("ana")).thenReturn(Optional.of(ana));
    }
    @AfterEach void cleanup(){SecurityContextHolder.clearContext();}
    @Test void publicProfileHasOnlyPublicFields(){
        ana.setDescription("Me gustan las curvas");
        assertEquals(new ProfileResponse("ana","Ana","Me gustan las curvas"),service.get("ana"));
        assertEquals(List.of("username","name","description","photo"),Arrays.stream(ProfileResponse.class.getRecordComponents()).map(java.lang.reflect.RecordComponent::getName).toList());
    }
    @Test void profileUpdateAlwaysUsesAuthenticatedUser(){
        service.update(new ProfileRequest(" Nombre nuevo ","Descripción"));
        assertEquals("Nombre nuevo",ana.getName());assertEquals("Descripción",ana.getDescription());
        assertEquals("private@example.test",ana.getEmail());assertEquals("hash",ana.getPassword());
    }
    @Test void searchIsPagedAndUsesBothNameAndUsername(){
        when(users.findByUsernameContainingIgnoreCaseOrNameContainingIgnoreCase("ana","ana",page)).thenReturn(new PageImpl<>(List.of(ana)));
        assertEquals("ana",service.search(" ana ",page).getContent().get(0).username());
    }
    @Test void profileRoutesUseVisibilityOfCurrentViewer(){
        when(users.findById("bea")).thenReturn(Optional.of(new User("bea","hash","Bea","bea@example.test")));
        when(routes.findByOwnerVisible("bea","ana",page)).thenReturn(Page.empty());
        assertTrue(service.routes("bea",page).isEmpty());
        verify(routes).findByOwnerVisible("bea","ana",page);
    }
    @Test void wrongCurrentPasswordDoesNotChangeAnything(){
        when(passwords.matches("wrong","hash")).thenReturn(false);
        assertThrows(BadRequestException.class,()->service.changePassword(new PasswordRequest("wrong","new-password")));
        assertEquals("hash",ana.getPassword());verifyNoInteractions(tokens);verify(passwords,never()).encode(anyString());
    }
    @Test void passwordChangeHashesItAndInvalidatesRenewal(){
        when(passwords.matches("correct","hash")).thenReturn(true);when(passwords.encode("new-password")).thenReturn("new-hash");
        service.changePassword(new PasswordRequest("correct","new-password"));
        assertEquals("new-hash",ana.getPassword());verify(tokens).invalidateUser("ana");
    }
    @Test void followIsIdempotentAndCannotFollowSelf(){
        User bea=new User("bea","hash","Bea","bea@example.test");
        when(users.findById("bea")).thenReturn(Optional.of(bea));
        when(users.findForUpdate("ana")).thenReturn(Optional.of(ana));
        assertThrows(BadRequestException.class,()->service.follow("ana",true));
        assertTrue(service.follow("bea",true).following());
        service.follow("bea",true);
        assertEquals(1,ana.getFollowing().size());
        assertFalse(service.follow("bea",false).following());
        assertTrue(ana.getFollowing().isEmpty());
    }
    @Test void photoUsesCurrentUserAndRejectsInvalidImages(){
        assertThrows(BadRequestException.class,()->service.photo(new ProfilePhotoRequest(new byte[]{1,2,3})));
        byte[] photo={(byte)255,(byte)216,(byte)255,0};
        assertArrayEquals(photo,service.photo(new ProfilePhotoRequest(photo)).photo());
        assertNull(service.photo(new ProfilePhotoRequest(null)).photo());
    }
    @Test void followingRoutesUseOnlyCurrentViewer(){
        when(routes.findFollowing("ana",page)).thenReturn(Page.empty());
        assertTrue(service.followingRoutes(page).isEmpty());
        verify(routes).findFollowing("ana",page);
    }
    @Test void savesPublicationsForTheAuthenticatedUserAndIsIdempotent(){
        Route route=new Route();
        Publication publication=new Publication(ana,route,"Salida","Texto",null,java.time.LocalDateTime.now());
        publication.setId(8L);
        when(users.findForUpdate("ana")).thenReturn(Optional.of(ana));
        when(publications.findById(8L)).thenReturn(Optional.of(publication));
        when(savedPublications.findByUserUsernameAndPublicationId("ana",8L)).thenReturn(Optional.empty());

        service.savePublication(8L);
        var saved=org.mockito.ArgumentCaptor.forClass(SavedPublication.class);
        verify(savedPublications).save(saved.capture());
        assertSame(ana,saved.getValue().getUser());
        assertSame(publication,saved.getValue().getPublication());
        assertNotNull(saved.getValue().getSavedAt());

        when(savedPublications.findByUserUsernameAndPublicationId("ana",8L))
                .thenReturn(Optional.of(saved.getValue()));
        service.savePublication(8L);
        verify(savedPublications).save(any(SavedPublication.class));
    }
    @Test void canSavePublicationWithoutSavingItsRoute(){
        Publication publication=new Publication(ana,null,"Salida","Texto",null,java.time.LocalDateTime.now());
        when(users.findForUpdate("ana")).thenReturn(Optional.of(ana));
        when(publications.findById(9L)).thenReturn(Optional.of(publication));
        when(savedPublications.findByUserUsernameAndPublicationId("ana",9L)).thenReturn(Optional.empty());

        service.savePublication(9L);

        var saved=org.mockito.ArgumentCaptor.forClass(SavedPublication.class);
        verify(savedPublications).save(saved.capture());
        assertSame(publication,saved.getValue().getPublication());
        verifyNoInteractions(savedRoutes);
    }
    @Test void savedPublicationsArePagedAndUseTheAuthenticatedUsersList(){
        Publication publication=new Publication(ana,new Route(),"Salida","Texto",null,java.time.LocalDateTime.now());
        publication.setId(10L);
        SavedPublication saved=new SavedPublication();saved.setPublication(publication);
        when(savedPublications.findByUserUsernameOrderBySavedAtDesc("ana",page))
                .thenReturn(new PageImpl<>(List.of(saved),page,1));
        assertEquals(10L,service.savedPublications(page).getContent().get(0).id());
        verify(savedPublications).findByUserUsernameOrderBySavedAtDesc("ana",page);
    }
    @Test void removingSavedPublicationUsesOnlyTheAuthenticatedUsersAssociation(){
        when(users.findForUpdate("ana")).thenReturn(Optional.of(ana));
        service.removeSavedPublication(11L);
        verify(savedPublications).deleteByUserUsernameAndPublicationId("ana",11L);
    }
    @Test void savesRoutesIndependentlyAndIsIdempotent(){
        User bruno=new User("bruno","hash","Bruno","bruno@example.test");
        Route route=new Route(bruno,"Costa",null,null,java.time.LocalDateTime.now());
        route.setId(12L);
        when(users.findForUpdate("ana")).thenReturn(Optional.of(ana));
        when(routes.findById(12L)).thenReturn(Optional.of(route));
        when(savedRoutes.findByUserUsernameAndRouteId("ana",12L)).thenReturn(Optional.empty());

        service.saveRoute(12L);

        var saved=org.mockito.ArgumentCaptor.forClass(SavedRoute.class);
        verify(savedRoutes).save(saved.capture());
        assertSame(route,saved.getValue().getRoute());
        assertSame(ana,saved.getValue().getUser());
        assertNotNull(saved.getValue().getSavedAt());
        when(savedRoutes.findByUserUsernameAndRouteId("ana",12L)).thenReturn(Optional.of(saved.getValue()));
        service.saveRoute(12L);
        verify(savedRoutes).save(any(SavedRoute.class));
    }
    @Test void cannotSaveAnotherUsersPrivateRoute(){
        Route route=new Route(new User("bruno","hash","Bruno","bruno@example.test"),
                "Privada",null,null,java.time.LocalDateTime.now());
        route.setPrivateRoute(true);
        when(users.findForUpdate("ana")).thenReturn(Optional.of(ana));
        when(routes.findById(13L)).thenReturn(Optional.of(route));

        assertThrows(ResourceNotFoundException.class,()->service.saveRoute(13L));
        verify(savedRoutes,never()).save(any());
    }
    @Test void savedRoutesArePagedAndUseTheAuthenticatedUsersList(){
        Route route=new Route(ana,"Costa",null,null,java.time.LocalDateTime.now());
        route.setId(14L);
        SavedRoute saved=new SavedRoute();saved.setRoute(route);
        when(savedRoutes.findVisibleByUserUsername("ana",page))
                .thenReturn(new PageImpl<>(List.of(saved),page,1));

        assertEquals(14L,service.savedRoutes(page).getContent().get(0).id());
        verify(savedRoutes).findVisibleByUserUsername("ana",page);
        verifyNoInteractions(savedPublications);
    }
    @Test void removingSavedRouteUsesOnlyTheAuthenticatedUsersAssociation(){
        when(users.findForUpdate("ana")).thenReturn(Optional.of(ana));
        service.removeSavedRoute(15L);
        verify(savedRoutes).deleteByUserUsernameAndRouteId("ana",15L);
    }
    @Test void connectionListsArePagedAndUseRequestedProfile(){
        when(users.findFollowerProfiles("ana",page)).thenReturn(new PageImpl<>(List.of(ana)));
        when(users.findFollowingProfiles("ana",page)).thenReturn(Page.empty());
        assertEquals("ana",service.followers("ana",page).getContent().get(0).username());
        assertTrue(service.following("ana",page).isEmpty());
        assertThrows(ResourceNotFoundException.class,()->service.followers("missing",page));
    }
    @Test void missingProfileIs404(){assertThrows(ResourceNotFoundException.class,()->service.get("missing"));}
}
