package gal.usc.etse.es.motorhome.service;

import gal.usc.etse.es.motorhome.exception.BadRequestException;
import gal.usc.etse.es.motorhome.model.dto.MotorbikeRequest;
import gal.usc.etse.es.motorhome.model.entity.*;
import gal.usc.etse.es.motorhome.repository.*;
import org.junit.jupiter.api.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MotorbikePhotoTest {
    final MotorbikeRepository bikes=mock(MotorbikeRepository.class);
    final UserRepository users=mock(UserRepository.class);
    final MotorbikeService service=new MotorbikeService(bikes,users,mock(gal.usc.etse.es.motorhome.repository.PublicationRepository.class));
    final User ana=new User("ana","hash","Ana","ana@example.test");
    final byte[] jpeg={(byte)255,(byte)216,(byte)255,0};
    Motorbike bike;
    @BeforeEach void setup(){
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated("ana",null,List.of()));
        bike=new Motorbike(ana,"Honda","CB500",2020);bike.setId(1L);
        when(users.findById("ana")).thenReturn(Optional.of(ana));
        when(bikes.findById(1L)).thenReturn(Optional.of(bike));
        when(bikes.save(any())).thenAnswer(i->i.getArgument(0));
    }
    @AfterEach void cleanup(){SecurityContextHolder.clearContext();}
    @Test void savesPhotoOnCreationAndReturnsIt(){
        var response=service.create(new MotorbikeRequest("Honda","CB500",2020,jpeg));
        assertArrayEquals(jpeg,response.photo());assertEquals("ana",response.ownerUsername());
    }
    @Test void canReplaceAndRemovePhoto(){
        assertArrayEquals(jpeg,service.update(1L,new MotorbikeRequest("Honda","CB500",2020,jpeg)).photo());
        assertNull(service.update(1L,new MotorbikeRequest("Honda","CB500",2020,null)).photo());
        assertNull(bike.getPhoto());
    }
    @Test void invalidOrOversizedPhotoIsRejectedWithoutSaving(){
        assertThrows(BadRequestException.class,()->service.create(new MotorbikeRequest("Honda","CB500",2020,new byte[]{1,2,3})));
        byte[] large=new byte[2097153];System.arraycopy(jpeg,0,large,0,jpeg.length);
        assertThrows(BadRequestException.class,()->service.update(1L,new MotorbikeRequest("Honda","CB500",2020,large)));
        verify(bikes,never()).save(any());assertNull(bike.getPhoto());
    }
    @Test void otherUserCannotReplacePhoto(){
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated("bea",null,List.of()));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            ()->service.update(1L,new MotorbikeRequest("Honda","CB500",2020,jpeg)));
        assertNull(bike.getPhoto());verify(bikes,never()).save(any());
    }
    @Test void specificationsAreSavedAndReturnedTogetherWithPhoto(){
        var response=service.create(new MotorbikeRequest("Honda","CB500",2020,jpeg,471,47.5,189.0,"Naked","Mi primera moto"));
        assertEquals(471,response.displacementCc());assertEquals(47.5,response.powerCv());
        assertEquals(189.0,response.weightKg());assertEquals("Naked",response.category());
        assertEquals("Mi primera moto",response.description());assertArrayEquals(jpeg,response.photo());
    }
    @Test void optionalSpecificationsCanBeEditedAndCleared(){
        service.update(1L,new MotorbikeRequest("Honda","CB500",2020,jpeg,471,47.5,189.0,"Naked","Descripción"));
        assertEquals(471,bike.getDisplacementCc());assertEquals(47.5,bike.getPowerCv());
        service.update(1L,new MotorbikeRequest("Honda","CB500",2020,jpeg,null,null,null,null,null));
        assertNull(bike.getDisplacementCc());assertNull(bike.getPowerCv());assertNull(bike.getWeightKg());
        assertNull(bike.getCategory());assertNull(bike.getDescription());assertArrayEquals(jpeg,bike.getPhoto());
    }
}
