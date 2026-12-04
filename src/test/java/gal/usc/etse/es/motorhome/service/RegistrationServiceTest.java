package gal.usc.etse.es.motorhome.service;
import gal.usc.etse.es.motorhome.repository.UserRepository;
import gal.usc.etse.es.motorhome.model.dto.RegisterRequest;
import gal.usc.etse.es.motorhome.model.entity.User;
import gal.usc.etse.es.motorhome.exception.*;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class RegistrationServiceTest {
    final UserRepository users=mock(UserRepository.class);
    final PasswordEncoder passwords=mock(PasswordEncoder.class);
    final RegistrationService service=new RegistrationService(users,passwords);
    @Test void hashesPasswordAndNormalizesEmail(){
        when(passwords.encode("password123")).thenReturn("hash");
        when(users.saveAndFlush(any(User.class))).thenAnswer(i->i.getArgument(0));
        assertEquals("ana",service.register(new RegisterRequest("ana"," Ana ","ANA@example.test","password123")).username());
        verify(users).saveAndFlush(argThat(u->u.getPassword().equals("hash")&&u.getEmail().equals("ana@example.test")&&u.getName().equals("Ana")));
    }
    @Test void duplicateIsConflict(){
        when(users.existsByEmailIgnoreCase("ana@example.test")).thenReturn(true);
        assertThrows(ResourceConflictException.class,()->service.register(new RegisterRequest("ana","Ana","ana@example.test","password123")));
        verifyNoInteractions(passwords);
    }
    @Test void reservedUsernameAndLongUtf8PasswordAreRejected(){
        assertThrows(BadRequestException.class,()->service.register(new RegisterRequest("me","Ana","a@example.test","password123")));
        assertThrows(BadRequestException.class,()->service.register(new RegisterRequest("ana","Ana","a@example.test","á".repeat(40))));
    }
}
