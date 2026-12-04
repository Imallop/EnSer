package gal.usc.etse.es.motorhome.service;

import gal.usc.etse.es.motorhome.exception.InvalidRefreshTokenException;
import gal.usc.etse.es.motorhome.model.dto.LoginRequest;
import gal.usc.etse.es.motorhome.model.dto.TokenResponse;
import gal.usc.etse.es.motorhome.model.dto.User;
import gal.usc.etse.es.motorhome.model.entity.RefreshToken;
import gal.usc.etse.es.motorhome.repository.RefreshTokenRepository;
import gal.usc.etse.es.motorhome.repository.UserRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import java.security.KeyPair;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthenticationService {
    private final AuthenticationManager authenticationManager;
    private final KeyPair keyPair;
    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;

    @Value("${auth.jwt.ttl:PT15M}")
    private Duration tokenTTL;

    @Value("${auth.refresh.ttl:P14D}")
    private Duration refreshTTL;

    @Autowired
    public AuthenticationService(
            AuthenticationManager authenticationManager,
            KeyPair keyPair,
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository) {
        this.authenticationManager = authenticationManager;
        this.keyPair = keyPair;
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
    }

    @Transactional(readOnly = true)
    public TokenResponse login(LoginRequest request) {
        Authentication auth = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(request.email(), request.password()));
        var user = userRepository.findById(auth.getName())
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

    @Transactional(readOnly = true)
    public TokenResponse refresh(String refreshToken) {
        RefreshToken previous = refreshTokenRepository.findById(refreshToken)
                .orElseThrow(InvalidRefreshTokenException::new);
        var user = userRepository.findById(previous.getUser())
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

    @Transactional(readOnly = true)
    public User parseJWT(String token) throws JwtException {
        Claims claims = Jwts.parser()
                .verifyWith(keyPair.getPublic())
                .build()
                .parseSignedClaims(token)
                .getPayload();

        String username = claims.getSubject();
        if (username == null) throw new UsernameNotFoundException("Username not found");
        return userRepository.findById(username)
                .map(User::from)
                .orElseThrow(() -> new UsernameNotFoundException("Username not found"));
    }
}
