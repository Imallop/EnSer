package gal.usc.etse.es.motorhome.service;

import gal.usc.etse.es.motorhome.exception.InvalidRefreshTokenException;
import gal.usc.etse.es.motorhome.model.entity.RefreshToken;
import gal.usc.etse.es.motorhome.model.dto.User;
import gal.usc.etse.es.motorhome.model.dto.TokenResponse;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.access.hierarchicalroles.RoleHierarchyImpl;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.security.KeyPair;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Service
public class AuthenticationService {
    private final AuthenticationManager authenticationManager;
    private final KeyPair keyPair;
    private final gal.usc.etse.es.motorhome.repository.UserRepository userRepository;
    private final gal.usc.etse.es.motorhome.repository.RefreshTokenRepository refreshTokenRepository;

    @Value("${auth.jwt.ttl:PT15M}")
    private Duration tokenTTL;

    @Value("${auth.refresh.ttl:P14D}")
    private Duration refreshTTL;

    @Autowired
    public AuthenticationService(
            AuthenticationManager authenticationManager,
            KeyPair keyPair,
            gal.usc.etse.es.motorhome.repository.UserRepository userRepository,
            gal.usc.etse.es.motorhome.repository.RefreshTokenRepository refreshTokenRepository) {
        this.authenticationManager = authenticationManager;
        this.keyPair = keyPair;
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
    }

    public TokenResponse login(gal.usc.etse.es.motorhome.model.dto.LoginRequest request) {
        Authentication auth = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(request.email(), request.password()));
        var user = userRepository.findByUsername(auth.getName())
                .orElseThrow(() -> new UsernameNotFoundException(auth.getName()));
        User access = issueToken(user);
        RefreshToken refresh = newRefreshToken(user.getUsername());
        refreshTokenRepository.save(refresh);
        return response(access, refresh);
    }

    private User issueToken(gal.usc.etse.es.motorhome.model.entity.User user) {
        Instant now = Instant.now();
        String token = Jwts.builder()
                .subject(user.getUsername())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(tokenTTL)))
                .notBefore(Date.from(now))
                .signWith(keyPair.getPrivate())
                .compact();
        return new User(user.getUsername(), token, user.getName());
    }

    public TokenResponse refresh(String refreshToken) {
        RefreshToken previous = refreshTokenRepository.findById(refreshToken)
                .orElseThrow(InvalidRefreshTokenException::new);
        var user = userRepository.findByUsername(previous.getUser())
                .orElseThrow(InvalidRefreshTokenException::new);
        User access = issueToken(user);
        RefreshToken replacement = newRefreshToken(user.getUsername());
        if (!refreshTokenRepository.rotate(previous, replacement)) {
            throw new InvalidRefreshTokenException();
        }
        return response(access, replacement);
    }

    public void logout(String refreshToken) {
        refreshTokenRepository.findById(refreshToken).ifPresent(refreshTokenRepository::delete);
    }

    private RefreshToken newRefreshToken(String username) {
        return new RefreshToken(UUID.randomUUID().toString(), username, refreshTTL.toSeconds());
    }

    private TokenResponse response(User access, RefreshToken refresh) {
        return new TokenResponse(access.id(), access.token(), access.name(), refresh.getToken(),
                tokenTTL.toSeconds(), refreshTTL.toSeconds());
    }

    public User parseJWT(String token) throws JwtException {
        Claims claims = Jwts.parser()
                .verifyWith(keyPair.getPublic())
                .build()
                .parseSignedClaims(token)
                .getPayload();

        String username = claims.getSubject();
        var user = userRepository.findByUsername(username);

        if (user.isPresent()) {
            return User.from(user.get());
        } else {
            throw new UsernameNotFoundException("Username not found");
        }
    }

    public RoleHierarchy loadRoleHierarchy() {
        // Roles removed: return empty hierarchy
        return RoleHierarchyImpl.withRolePrefix("").build();
    }
}
