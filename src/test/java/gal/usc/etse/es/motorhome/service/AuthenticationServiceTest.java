package gal.usc.etse.es.motorhome.service;

import gal.usc.etse.es.motorhome.model.dto.LoginRequest;
import gal.usc.etse.es.motorhome.model.entity.User;
import gal.usc.etse.es.motorhome.repository.RefreshTokenRepository;
import gal.usc.etse.es.motorhome.repository.UserRepository;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.util.ReflectionTestUtils;

import java.security.KeyPair;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuthenticationServiceTest {
    @Test
    void issuesVerifiableJwtWithStoredIdentityAndRejectsWrongCredentials() {
        AuthenticationManager manager = mock(AuthenticationManager.class);
        UserRepository users = mock(UserRepository.class);
        KeyPair keys = Jwts.SIG.RS256.keyPair().build();
        var service = new AuthenticationService(manager, keys, users, mock(RefreshTokenRepository.class));
        ReflectionTestUtils.setField(service, "tokenTTL", Duration.ofMinutes(15));
        ReflectionTestUtils.setField(service, "refreshTTL", Duration.ofDays(14));
        when(manager.authenticate(any())).thenReturn(
                UsernamePasswordAuthenticationToken.authenticated("ana", null, List.of()));
        when(users.findByUsername("ana")).thenReturn(Optional.of(
                new User("ana", "hash", "Nombre real", "ana@example.test")));
        var response = service.login(new LoginRequest("ana@example.test", "password"));
        var claims = Jwts.parser().verifyWith(keys.getPublic()).build()
                .parseSignedClaims(response.token()).getPayload();
        assertEquals("ana", claims.getSubject());
        assertEquals("Nombre real", response.name());
        assertTrue(claims.getExpiration().after(claims.getIssuedAt()));
        when(manager.authenticate(any())).thenThrow(new BadCredentialsException("wrong"));
        assertThrows(BadCredentialsException.class, () -> service.login(new LoginRequest("ana@example.test", "wrong")));
    }
    @Test
    void rejectsExpiredAndWronglySignedTokens() {
        var keys = Jwts.SIG.RS256.keyPair().build();
        var users = mock(UserRepository.class);
        var service = new AuthenticationService(mock(AuthenticationManager.class), keys, users, mock(RefreshTokenRepository.class));
        String expired = Jwts.builder().subject("ana")
                .expiration(java.util.Date.from(java.time.Instant.now().minusSeconds(60)))
                .signWith(keys.getPrivate()).compact();
        String wrongSignature = Jwts.builder().subject("ana")
                .signWith(Jwts.SIG.RS256.keyPair().build().getPrivate()).compact();
        assertThrows(io.jsonwebtoken.ExpiredJwtException.class, () -> service.parseJWT(expired));
        assertThrows(io.jsonwebtoken.JwtException.class, () -> service.parseJWT(wrongSignature));
        verifyNoInteractions(users);
    }

    @Test
    void authenticatesEmailAndPasswordAndKeepsUsernameAsIdentity() {
        var users = mock(UserRepository.class);
        var encoder = org.springframework.security.crypto.factory.PasswordEncoderFactories.createDelegatingPasswordEncoder();
        when(users.findByEmail("ana@example.test")).thenReturn(Optional.of(
                new User("ana", encoder.encode("password"), "Ana", "ana@example.test")));
        var provider = new org.springframework.security.authentication.dao.DaoAuthenticationProvider(new UserService(users));
        provider.setPasswordEncoder(encoder);
        var manager = new org.springframework.security.authentication.ProviderManager(provider);
        var result = manager.authenticate(UsernamePasswordAuthenticationToken.unauthenticated("ana@example.test", "password"));
        assertEquals("ana", result.getName());
        assertThrows(BadCredentialsException.class, () -> manager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated("ana@example.test", "wrong")));
        assertThrows(BadCredentialsException.class, () -> manager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated("ana", "password")));
    }
}
