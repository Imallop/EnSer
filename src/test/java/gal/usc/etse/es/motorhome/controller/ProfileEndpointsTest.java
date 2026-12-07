package gal.usc.etse.es.motorhome.controller;

import gal.usc.etse.es.motorhome.configuration.SecurityConfiguration;
import gal.usc.etse.es.motorhome.filter.JWTFilter;
import gal.usc.etse.es.motorhome.model.dto.*;
import gal.usc.etse.es.motorhome.service.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.*;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(SpringExtension.class)
@WebAppConfiguration
@ContextConfiguration(classes = ProfileEndpointsTest.Config.class)
class ProfileEndpointsTest {
    @Configuration @EnableWebMvc
    @org.springframework.data.web.config.EnableSpringDataWebSupport
    @org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
    @Import({SecurityConfiguration.class, JWTFilter.class, RouteController.class, RouteWaypointController.class,
            PlaceController.class, PublicationCommentController.class, ProfileController.class, ApiExceptionHandler.class})
    static class Config {
        @Bean static org.springframework.core.convert.ConversionService conversionService() {
            return new org.springframework.boot.convert.ApplicationConversionService();
        }
        @Bean ProfileService profiles() { return mock(ProfileService.class); }
        @Bean RouteService routes() { return mock(RouteService.class); }
        @Bean RouteWaypointService waypoints() { return mock(RouteWaypointService.class); }
        @Bean PlaceService places() { return mock(PlaceService.class); }
        @Bean CommentService comments() { return mock(CommentService.class); }
        @Bean AuthenticationService authentication() {
            var service = mock(AuthenticationService.class);
            when(service.parseJWT("valid")).thenReturn(new User("ana", null, "Ana"));
            return service;
        }
    }
    @Autowired WebApplicationContext context;
    @Autowired RouteService routes;
    @Autowired RouteWaypointService points;
    @Autowired PlaceService places;
    @Autowired CommentService comments;
    ProfileService profiles;
    MockMvc mvc;
    @BeforeEach void setup() {
        routes = org.springframework.test.util.AopTestUtils.getUltimateTargetObject(context.getBean(RouteService.class));
        points = org.springframework.test.util.AopTestUtils.getUltimateTargetObject(context.getBean(RouteWaypointService.class));
        places = org.springframework.test.util.AopTestUtils.getUltimateTargetObject(context.getBean(PlaceService.class));
        comments = org.springframework.test.util.AopTestUtils.getUltimateTargetObject(context.getBean(CommentService.class));
        profiles = org.springframework.test.util.AopTestUtils.getUltimateTargetObject(context.getBean(ProfileService.class));
        reset(routes, points, places, comments, profiles);
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }
    @Test void publicProfileRequiresLoginAndNeverReturnsCredentials() throws Exception {
        when(profiles.get("bea")).thenReturn(new ProfileResponse("bea","Bea","Me gusta viajar"));
        mvc.perform(get("/users/bea")).andExpect(status().isUnauthorized());
        mvc.perform(get("/users/bea").header("Authorization","Bearer valid"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.username").value("bea"))
                .andExpect(jsonPath("$.email").doesNotExist()).andExpect(jsonPath("$.password").doesNotExist());
    }
    @Test void savedPublicationEndpointsRequireAuthenticationAndUseCurrentProfileService() throws Exception {
        when(profiles.savedPublications(any())).thenReturn(
                org.springframework.data.domain.Page.empty(org.springframework.data.domain.PageRequest.of(0,12)));
        mvc.perform(get("/users/me/saved-publications")).andExpect(status().isUnauthorized());
        mvc.perform(get("/users/me/saved-publications").header("Authorization","Bearer valid"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content").isArray());
        mvc.perform(put("/users/me/saved-publications/7").header("Authorization","Bearer valid"))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/users/me/saved-publications/7").header("Authorization","Bearer valid"))
                .andExpect(status().isNoContent());
        verify(profiles).savedPublications(any());
        verify(profiles).savePublication(7L);
        verify(profiles).removeSavedPublication(7L);
    }
    @Test void savedRouteEndpointsRequireAuthenticationAndUseCurrentProfileService() throws Exception {
        when(profiles.savedRoutes(any())).thenReturn(
                org.springframework.data.domain.Page.empty(org.springframework.data.domain.PageRequest.of(0,12)));
        mvc.perform(get("/users/me/saved-routes")).andExpect(status().isUnauthorized());
        mvc.perform(get("/users/me/saved-routes").header("Authorization","Bearer valid"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content").isArray());
        mvc.perform(put("/users/me/saved-routes/7").header("Authorization","Bearer valid"))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/users/me/saved-routes/7").header("Authorization","Bearer valid"))
                .andExpect(status().isNoContent());
        verify(profiles).savedRoutes(any());
        verify(profiles).saveRoute(7L);
        verify(profiles).removeSavedRoute(7L);
    }
    @Test void invalidProfileAndPasswordAreRejected() throws Exception {
        mvc.perform(put("/users/me").header("Authorization","Bearer valid")
                .contentType("application/json").content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/users/me/password").header("Authorization","Bearer valid")
                .contentType("application/json").content("{\"currentPassword\":\"old\",\"newPassword\":\"short\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(profiles);
    }
    @Test void bulkPointsValidateIdsBeforeCallingService() throws Exception {
        mvc.perform(put("/routes/1/waypoints").header("Authorization","Bearer valid")
                .contentType("application/json").content("{\"placeIds\":[-1]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/routes/1/waypoints").header("Authorization","Bearer valid")
                .contentType("application/json").content("{\"placeIds\":[1,2,1]}"))
                .andExpect(status().isOk());
        verify(points).replace(1L,new WaypointListRequest(List.of(1L,2L,1L)));
    }
    @Test void preferencesRejectValuesOutsideValhallaRanges() throws Exception {
        mvc.perform(post("/routes").header("Authorization","Bearer valid")
                .contentType("application/json").content("{\"name\":\"Ruta\",\"privateRoute\":false,\"useCurvature\":2,\"topSpeed\":999}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(routes);
    }
}
