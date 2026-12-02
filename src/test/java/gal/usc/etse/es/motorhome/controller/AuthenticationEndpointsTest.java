package gal.usc.etse.es.motorhome.controller;

import gal.usc.etse.es.motorhome.configuration.SecurityConfiguration;
import gal.usc.etse.es.motorhome.filter.JWTFilter;
import gal.usc.etse.es.motorhome.model.dto.MotorbikeRequest;
import gal.usc.etse.es.motorhome.model.dto.MotorbikeResponse;
import gal.usc.etse.es.motorhome.service.AuthenticationService;
import gal.usc.etse.es.motorhome.service.MotorbikeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(SpringExtension.class)
@WebAppConfiguration
@ContextConfiguration(classes = AuthenticationEndpointsTest.Config.class)
class AuthenticationEndpointsTest {
    @Configuration
    @org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
    @EnableWebMvc
    @Import({SecurityConfiguration.class, JWTFilter.class, AuthenticationController.class, ApiExceptionHandler.class})
    static class Config {
        @Bean
        static org.springframework.core.convert.ConversionService conversionService() {
            return new org.springframework.boot.convert.ApplicationConversionService();
        }
        @Bean
        MotorbikeService motorbikes() { return mock(MotorbikeService.class); }
        @Bean
        AuthenticationService authentication() {
            var service = mock(AuthenticationService.class);
            when(service.loadRoleHierarchy()).thenReturn(mock(RoleHierarchy.class));
            return service;
        }
    }

    @Autowired WebApplicationContext context;
    @Autowired MotorbikeService motorbikes;
    @Autowired AuthenticationService authentication;
    MockMvc mvc;

    @BeforeEach
    void setUp() {
        reset(motorbikes);
        clearInvocations(authentication);
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void loginAndRefreshArePublicAndIgnoreExpiredAccessToken() throws Exception {
        var result = new gal.usc.etse.es.motorhome.model.dto.TokenResponse(
                "ana", "new-jwt", "Ana", "b7af846e-9dcf-4bb5-b719-5fcc4aa23e61", 900, 1209600);
        when(authentication.login(any(gal.usc.etse.es.motorhome.model.dto.LoginRequest.class))).thenReturn(result);
        when(authentication.refresh(result.refreshToken())).thenReturn(result);
        mvc.perform(post("/auth/login").header("Authorization", "Bearer expired")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"ana@example.test\",\"password\":\"password\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.refreshToken").value(result.refreshToken()));
        mvc.perform(post("/auth/refresh").header("Authorization", "Bearer expired")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + result.refreshToken() + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.token").value("new-jwt"));
        verify(authentication, never()).parseJWT("expired");
    }

    @Test
    void invalidRefreshIs401AndMalformedRequestsAre400() throws Exception {
        when(authentication.refresh("b7af846e-9dcf-4bb5-b719-5fcc4aa23e61"))
                .thenThrow(new gal.usc.etse.es.motorhome.exception.InvalidRefreshTokenException());
        mvc.perform(post("/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"b7af846e-9dcf-4bb5-b719-5fcc4aa23e61\"}"))
                .andExpect(status().isUnauthorized());
        for (String body : java.util.List.of("{}", "{\"refreshToken\":\"\"}", "{\"refreshToken\":\"invalid\"}")) {
            mvc.perform(post("/auth/refresh").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void logoutDoesNotRequireAnAccessToken() throws Exception {
        mvc.perform(post("/auth/logout").contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"b7af846e-9dcf-4bb5-b719-5fcc4aa23e61\"}"))
                .andExpect(status().isNoContent());
        verify(authentication).logout("b7af846e-9dcf-4bb5-b719-5fcc4aa23e61");
    }
}
