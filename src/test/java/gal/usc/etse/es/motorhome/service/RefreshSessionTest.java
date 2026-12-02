package gal.usc.etse.es.motorhome.service;

import gal.usc.etse.es.motorhome.exception.InvalidRefreshTokenException;
import gal.usc.etse.es.motorhome.model.dto.LoginRequest;
import gal.usc.etse.es.motorhome.model.entity.RefreshToken;
import gal.usc.etse.es.motorhome.model.entity.User;
import gal.usc.etse.es.motorhome.repository.RefreshTokenRepository;
import gal.usc.etse.es.motorhome.repository.UserRepository;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class RefreshSessionTest {
    final AuthenticationManager manager = mock(AuthenticationManager.class);
    final UserRepository users = mock(UserRepository.class);
    final RefreshTokenRepository tokens = mock(RefreshTokenRepository.class);
    final java.security.KeyPair keys = Jwts.SIG.RS256.keyPair().build();
    final AuthenticationService service = new AuthenticationService(manager, keys, users, tokens);
    final User ana = new User("ana", "hash", "Ana", "ana@example.test");
    final String old = "b7af846e-9dcf-4bb5-b719-5fcc4aa23e61";

    @BeforeEach
    void setup() {
        ReflectionTestUtils.setField(service, "tokenTTL", Duration.ofMinutes(15));
        ReflectionTestUtils.setField(service, "refreshTTL", Duration.ofDays(14));
        when(users.findByUsername("ana")).thenReturn(Optional.of(ana));
    }

    @Test
    void loginIssuesBothTokensAndStoresRefreshWithRedisExpiry() {
        when(manager.authenticate(any())).thenReturn(
                UsernamePasswordAuthenticationToken.authenticated("ana", null, List.of()));
        var response = service.login(new LoginRequest("ana@example.test", "password"));
        var stored = ArgumentCaptor.forClass(RefreshToken.class);
        verify(tokens).save(stored.capture());
        assertEquals(response.refreshToken(), stored.getValue().getToken());
        assertEquals("ana", stored.getValue().getUser());
        assertEquals(1209600, stored.getValue().getTtl());
        assertEquals(900, response.expiresIn());
        assertEquals(1209600, response.refreshExpiresIn());
        assertEquals("ana", Jwts.parser().verifyWith(keys.getPublic()).build()
                .parseSignedClaims(response.token()).getPayload().getSubject());
    }

    @Test
    void refreshRotatesTokenAndDoesNotRequirePassword() {
        var previous = new RefreshToken(old, "ana", 0);
        when(tokens.findById(old)).thenReturn(Optional.of(previous));
        when(tokens.rotate(any(), any())).thenReturn(true);
        var result = service.refresh(old);
        assertNotEquals(old, result.refreshToken());
        var replacement = ArgumentCaptor.forClass(RefreshToken.class);
        verify(tokens).rotate(eq(previous), replacement.capture());
        assertEquals(result.refreshToken(), replacement.getValue().getToken());
        assertEquals("ana", replacement.getValue().getUser());
        verifyNoInteractions(manager);
    }

    @Test
    void rejectsExpiredRevokedOrUnknownTokenWithoutIssuingAnything() {
        when(tokens.findById(old)).thenReturn(Optional.empty());
        assertThrows(InvalidRefreshTokenException.class, () -> service.refresh(old));
        verifyNoInteractions(users, manager);
        verify(tokens, never()).rotate(any(), any());
    }

    @Test
    void rejectsConcurrentReuseWhenAtomicRotationFails() {
        when(tokens.findById(old)).thenReturn(Optional.of(new RefreshToken(old, "ana", 0)));
        when(tokens.rotate(any(), any())).thenReturn(false);
        assertThrows(InvalidRefreshTokenException.class, () -> service.refresh(old));
        verify(tokens, never()).save(any());
    }

    @Test
    void deletedUserCannotRenew() {
        when(tokens.findById(old)).thenReturn(Optional.of(new RefreshToken(old, "ana", 0)));
        when(users.findByUsername("ana")).thenReturn(Optional.empty());
        assertThrows(InvalidRefreshTokenException.class, () -> service.refresh(old));
        verify(tokens, never()).rotate(any(), any());
    }

    @Test
    void logoutRevokesOnlyThePresentedTokenAndIsIdempotent() {
        var stored = new RefreshToken(old, "ana", 0);
        when(tokens.findById(old)).thenReturn(Optional.of(stored), Optional.empty());
        service.logout(old);
        service.logout(old);
        verify(tokens, times(1)).delete(stored);
        verifyNoInteractions(users, manager);
    }
}
