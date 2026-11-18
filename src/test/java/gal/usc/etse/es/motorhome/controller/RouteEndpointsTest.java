package gal.usc.etse.es.motorhome.controller;

import gal.usc.etse.es.motorhome.configuration.SecurityConfiguration;
import gal.usc.etse.es.motorhome.filter.JWTFilter;
import gal.usc.etse.es.motorhome.model.dto.*;
import gal.usc.etse.es.motorhome.service.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.*;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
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
@ContextConfiguration(classes = RouteEndpointsTest.Config.class)
class RouteEndpointsTest {
    @Configuration @EnableWebMvc
    @org.springframework.data.web.config.EnableSpringDataWebSupport
    @org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
    @Import({SecurityConfiguration.class, JWTFilter.class, RouteController.class, RouteWaypointController.class,
            PlaceController.class, PublicationCommentController.class, ApiExceptionHandler.class})
    static class Config {
        @Bean static org.springframework.core.convert.ConversionService conversionService() {
            return new org.springframework.boot.convert.ApplicationConversionService();
        }
        @Bean RouteService routes() { return mock(RouteService.class); }
        @Bean RouteWaypointService waypoints() { return mock(RouteWaypointService.class); }
        @Bean PlaceService places() { return mock(PlaceService.class); }
        @Bean CommentService comments() { return mock(CommentService.class); }
        @Bean AuthenticationService authentication() {
            var service = mock(AuthenticationService.class);
            when(service.loadRoleHierarchy()).thenReturn(mock(RoleHierarchy.class));
            when(service.parseJWT("valid")).thenReturn(new User("ana", null, "Ana"));
            return service;
        }
    }
    @Autowired WebApplicationContext context;
    @Autowired RouteService routes;
    @Autowired RouteWaypointService points;
    @Autowired PlaceService places;
    @Autowired CommentService comments;
    MockMvc mvc;
    @BeforeEach void setup() {
        routes = org.springframework.test.util.AopTestUtils.getUltimateTargetObject(context.getBean(RouteService.class));
        points = org.springframework.test.util.AopTestUtils.getUltimateTargetObject(context.getBean(RouteWaypointService.class));
        places = org.springframework.test.util.AopTestUtils.getUltimateTargetObject(context.getBean(PlaceService.class));
        comments = org.springframework.test.util.AopTestUtils.getUltimateTargetObject(context.getBean(CommentService.class));
        reset(routes, points, places, comments);
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }
    @Test void allNestedReadEndpointsAreMappedAndRequireAuthentication() throws Exception {
        String[] paths = {"/routes/1/detail", "/routes/1/waypoints", "/routes/1/geometry",
                "/routes/1/publications", "/publications/1/comments"};
        when(routes.geometry(1L)).thenReturn(new RouteGeometryResponse("LineString", List.of(List.of(-8.0,42.0),List.of(-7.0,43.0))));
        for (String path : paths) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
            mvc.perform(get(path).header("Authorization", "Bearer valid")).andExpect(status().isOk());
        }
        verify(routes).detail(1L); verify(points).list(1L); verify(comments).listByPublication(eq(1L), any());
        mvc.perform(get("/routes/1/geometry").header("Authorization", "Bearer valid"))
                .andExpect(content().contentType("application/geo+json"))
                .andExpect(jsonPath("$.coordinates[0][0]").value(-8.0));
    }
    @Test void nestedWritesAndOrderUseCorrectMappingsAndValidateBody() throws Exception {
        var point = new RouteWaypointResponse(7L,1L,0,10L,20L,null,null,null,42,-8);
        when(points.create(eq(1L), any())).thenReturn(point);
        mvc.perform(post("/routes/1/waypoints").header("Authorization", "Bearer valid")
                .contentType("application/json").content("{\"placeId\":20}"))
                .andExpect(status().isCreated()).andExpect(header().string("Location", "http://localhost/routes/1/waypoints/7"));
        mvc.perform(put("/routes/1/waypoints/7").header("Authorization", "Bearer valid")
                .contentType("application/json").content("{\"placeId\":20,\"position\":0}"))
                .andExpect(status().isOk());
        mvc.perform(put("/routes/1/waypoints/order").header("Authorization", "Bearer valid")
                .contentType("application/json").content("{\"waypointIds\":[7]}"))
                .andExpect(status().isOk());
        mvc.perform(delete("/routes/1/waypoints/7").header("Authorization", "Bearer valid"))
                .andExpect(status().isNoContent());
        verify(points).reorder(1L,new WaypointOrderRequest(List.of(7L)));
        mvc.perform(post("/routes/1/waypoints").header("Authorization", "Bearer valid")
                .contentType("application/json").content("{\"placeId\":20,\"position\":-1}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/places").header("Authorization", "Bearer valid")
                .contentType("application/json").content("{\"latitude\":91,\"longitude\":0,\"type\":\"PRIVATE_POI\"}"))
                .andExpect(status().isBadRequest());
    }
    @Test void unavailableRoutingProviderIsReportedAsBadGateway() throws Exception {
        when(routes.calculate(1L)).thenThrow(new gal.usc.etse.es.motorhome.exception.RoutingException("No disponible"));
        mvc.perform(post("/routes/1/calculate").header("Authorization", "Bearer valid"))
                .andExpect(status().isBadGateway()).andExpect(jsonPath("$.detail").value("No disponible"));
    }
}
