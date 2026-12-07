package gal.usc.etse.es.motorhome.service;

import gal.usc.etse.es.motorhome.model.dto.PublicationRequest;
import gal.usc.etse.es.motorhome.model.entity.*;
import gal.usc.etse.es.motorhome.repository.*;
import gal.usc.etse.es.motorhome.exception.ResourceNotFoundException;
import org.junit.jupiter.api.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.time.LocalDateTime;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PublicationMotorbikeTest {
    final PublicationRepository publications=mock(PublicationRepository.class);
    final UserRepository users=mock(UserRepository.class);
    final RouteRepository routes=mock(RouteRepository.class);
    final MotorbikeRepository bikes=mock(MotorbikeRepository.class);
    final SavedPublicationRepository savedPublications=mock(SavedPublicationRepository.class);
    final PublicationService service=new PublicationService(publications,users,routes,bikes,savedPublications);
    final MotorbikeService garage=new MotorbikeService(bikes,users,publications);
    final User ana=new User("ana","hash","Ana","a@example.test");
    final Motorbike bike=new Motorbike(ana,"Honda","CB500",2020);
    Publication post;
    @BeforeEach void setup(){
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated("ana",null,List.of()));
        bike.setId(7L);bike.setPhoto(new byte[]{1,2,3});
        post=new Publication(ana,null,"Salida","Texto",null,LocalDateTime.now());post.setId(1L);
        when(users.findById("ana")).thenReturn(Optional.of(ana));
        when(bikes.findForUpdate(7L)).thenReturn(Optional.of(bike));
        when(publications.findById(1L)).thenReturn(Optional.of(post));
        when(publications.save(any())).thenAnswer(i->i.getArgument(0));
    }
    @AfterEach void cleanup(){SecurityContextHolder.clearContext();}
    PublicationRequest request(Long id){return new PublicationRequest(null,"Salida","Texto",null,id);}
    @Test void linksOwnBikeWithoutRequiringRouteAndReturnsSummary(){
        var response=service.create(request(7L));
        assertNull(response.routeId());assertEquals(7L,response.motorbike().id());
        assertEquals("Honda",response.motorbike().brand());assertArrayEquals(bike.getPhoto(),response.motorbike().photo());
    }
    @Test void bikeIsOptionalAndCanBeRemovedOnEdit(){
        assertNull(service.create(request(null)).motorbike());
        post.setMotorbike(bike);
        assertNull(service.update(1L,request(null)).motorbike());assertNull(post.getMotorbike());
    }
    @Test void rejectsAnotherUsersBikeOnCreateAndUpdate(){
        bike.setOwner(new User("bea","hash","Bea","b@example.test"));
        assertThrows(AccessDeniedException.class,()->service.create(request(7L)));
        assertThrows(AccessDeniedException.class,()->service.update(1L,request(7L)));
        verify(publications,never()).save(any());
    }
    @Test void missingBikeIs404(){assertThrows(ResourceNotFoundException.class,()->service.create(request(99L)));}
    @Test void deletingPublicationAlsoRemovesItsSavedReferences(){
        service.delete(1L);
        var order=inOrder(savedPublications,publications);
        order.verify(savedPublications).deleteByPublicationId(1L);
        order.verify(publications).delete(post);
    }
    @Test void deleteDetachesPublicationsBeforeDeletingBike(){
        garage.delete(7L);
        var order=inOrder(publications,bikes);order.verify(publications).detachMotorbike(7L);order.verify(bikes).delete(bike);
        verify(publications,never()).delete(any());
    }
    @Test void anotherUserCannotDetachOrDeleteBike(){
        bike.setOwner(new User("bea","hash","Bea","b@example.test"));
        assertThrows(AccessDeniedException.class,()->garage.delete(7L));
        verify(publications,never()).detachMotorbike(anyLong());verify(bikes,never()).delete(any());
    }
}
