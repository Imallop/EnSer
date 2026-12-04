package gal.usc.etse.es.motorhome.service;

import gal.usc.etse.es.motorhome.model.dto.*;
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
    final ProfileService service=new ProfileService(users,publications,routes,bikes,passwords,tokens);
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
    @Test void connectionListsArePagedAndUseRequestedProfile(){
        when(users.findFollowerProfiles("ana",page)).thenReturn(new PageImpl<>(List.of(ana)));
        when(users.findFollowingProfiles("ana",page)).thenReturn(Page.empty());
        assertEquals("ana",service.followers("ana",page).getContent().get(0).username());
        assertTrue(service.following("ana",page).isEmpty());
        assertThrows(ResourceNotFoundException.class,()->service.followers("missing",page));
    }
    @Test void missingProfileIs404(){assertThrows(ResourceNotFoundException.class,()->service.get("missing"));}
}
