package gal.usc.etse.es.motorhome.service;

import gal.usc.etse.es.motorhome.exception.ResourceConflictException;
import gal.usc.etse.es.motorhome.exception.ResourceNotFoundException;
import gal.usc.etse.es.motorhome.model.dto.PublicationResponse;
import gal.usc.etse.es.motorhome.model.dto.RouteCalculationResponse;
import gal.usc.etse.es.motorhome.model.dto.RouteDetailResponse;
import gal.usc.etse.es.motorhome.model.dto.RouteGeometryResponse;
import gal.usc.etse.es.motorhome.model.dto.RoutePreviewRequest;
import gal.usc.etse.es.motorhome.model.dto.RouteRequest;
import gal.usc.etse.es.motorhome.model.dto.RouteResponse;
import gal.usc.etse.es.motorhome.model.dto.RouteWaypointResponse;
import gal.usc.etse.es.motorhome.model.entity.Route;
import gal.usc.etse.es.motorhome.model.entity.RouteWaypoint;
import gal.usc.etse.es.motorhome.model.entity.User;
import gal.usc.etse.es.motorhome.repository.PublicationRepository;
import gal.usc.etse.es.motorhome.repository.RouteRepository;
import gal.usc.etse.es.motorhome.repository.SavedRouteRepository;
import gal.usc.etse.es.motorhome.repository.UserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.Objects;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import tools.jackson.databind.ObjectMapper;

@Service
@Validated
@PreAuthorize("isAuthenticated()")
@Transactional(readOnly = true)
public class RouteService {
    private final RouteRepository routes;
    private final UserRepository users;
    private final PublicationRepository publications;
    private final SavedRouteRepository savedRoutes;
    private final ValhallaService valhalla;
    private final ObjectMapper mapper;

    public RouteService(RouteRepository routes, UserRepository users, PublicationRepository publications,
            SavedRouteRepository savedRoutes, ValhallaService valhalla, ObjectMapper mapper) {
        this.routes = routes;
        this.users = users;
        this.publications = publications;
        this.savedRoutes = savedRoutes;
        this.valhalla = valhalla;
        this.mapper = mapper;
    }

    @Transactional
    public RouteResponse create(@NotNull @Valid RouteRequest request) {
        User owner = requireOwner(ResourceAccess.username());

        Route route = new Route(
                owner,
                request.name(),
                request.description(),
                null,
                LocalDateTime.now());

        route.setPrivateRoute(request.privateRoute());
        applyOptions(route, request);
        return RouteResponse.from(routes.save(route));
    }

    public RouteResponse findById(@NotNull Long id) {
        return RouteResponse.from(requireRoute(id));
    }

    public Page<RouteResponse> list(Pageable pageable) {
        return routes.findVisible(ResourceAccess.username(), pageable).map(RouteResponse::from);
    }

    public Page<RouteResponse> search(String query, Pageable pageable) {
        return routes.searchVisible(ResourceAccess.username(), query.strip(), pageable).map(RouteResponse::from);
    }

    @Transactional
    public RouteResponse update(@NotNull Long id, @NotNull @Valid RouteRequest request) {
        Route route = requireRouteForUpdate(id);
        ResourceAccess.requireOwner(route.getOwner().getUsername());
        if (Boolean.TRUE.equals(request.privateRoute()) && publications.existsByRouteId(id)) {
            throw new ResourceConflictException("Una ruta con publicaciones no puede ser privada");
        }
        route.setName(request.name());
        route.setDescription(request.description());
        applyOptions(route, request);
        route.setPrivateRoute(request.privateRoute());
        return RouteResponse.from(routes.save(route));
    }

    @Transactional
    public void delete(@NotNull Long id) {
        Route route = requireRouteForUpdate(id);
        ResourceAccess.requireOwner(route.getOwner().getUsername());
        publications.findByRouteId(id).forEach(publication -> publication.setRoute(null));
        savedRoutes.deleteByRouteId(id);
        routes.delete(route);
    }


    public RouteDetailResponse detail(Long id) {
        Route route = requireRoute(id);
        String viewer = ResourceAccess.username();
        return new RouteDetailResponse(RouteResponse.from(route), route.getWaypoints().stream()
                .sorted(Comparator.comparing(RouteWaypoint::getPosition))
                .map(point -> RouteWaypointResponse.from(point, viewer)).toList());
    }

    @Transactional
    public RouteResponse calculate(Long id) {
        Route route = requireRouteForUpdate(id);
        ResourceAccess.requireOwner(route.getOwner().getUsername());
        var points = route.getWaypoints().stream()
                .sorted(Comparator.comparing(RouteWaypoint::getPosition)).toList();
        var result = valhalla.calculate(route, points);
        route.setDistanceKm(result.distanceKm()); route.setDurationSeconds(result.durationSeconds());
        route.setGeometry(mapper.writeValueAsString(result.geometry()));
        route.setCalculatedAt(LocalDateTime.now());
        return RouteResponse.from(route);
    }

    public RouteGeometryResponse geometry(Long id) {
        Route route = requireRoute(id);
        if (route.getGeometry() == null || route.getCalculatedAt() == null)
            throw new ResourceConflictException("Debes calcular la ruta antes de consultar su geometría");
        return mapper.readValue(route.getGeometry(), RouteGeometryResponse.class);
    }

    public Page<PublicationResponse> publications(Long id, Pageable pageable) {
        requireRoute(id);
        return publications.findByRouteId(id, pageable).map(PublicationResponse::from);
    }

    public RouteCalculationResponse preview(RoutePreviewRequest request) {
        // La vista previa calcula sobre una ruta en memoria. Solo guardar escribe en la base de datos.
        Route draft = new Route();
        applyOptions(draft, request.route());
        return valhalla.calculatePoints(draft, request.points());
    }

    private void applyOptions(Route route, RouteRequest request) {
        double highways = request.useHighways() == null ? 0.5 : request.useHighways();
        double tolls = request.useTolls() == null ? 0.5 : request.useTolls();
        double trails = request.useTrails() == null ? 0.0 : request.useTrails();
        double curvature = request.useCurvature() == null ? 0.5 : request.useCurvature();
        double livingStreets = request.useLivingStreets() == null ? 0.1 : request.useLivingStreets();
        double tracks = request.useTracks() == null ? 0.0 : request.useTracks();
        double ferry = request.useFerry() == null ? 0.0 : request.useFerry();
        int topSpeed = request.topSpeed() == null ? 90 : request.topSpeed();

        if (!Objects.equals(route.getUseHighways(), highways) || !Objects.equals(route.getUseTolls(), tolls)
                || !Objects.equals(route.getUseTrails(), trails) || !Objects.equals(route.getUseCurvature(), curvature)
                || !Objects.equals(route.getUseLivingStreets(), livingStreets) || !Objects.equals(route.getUseTracks(), tracks)
                || !Objects.equals(route.getUseFerry(), ferry) || !Objects.equals(route.getTopSpeed(), topSpeed)) {
            route.invalidateCalculation();
        }
        route.setUseHighways(highways);
        route.setUseTolls(tolls);
        route.setUseTrails(trails);
        route.setUseCurvature(curvature);
        route.setUseLivingStreets(livingStreets);
        route.setUseTracks(tracks);
        route.setUseFerry(ferry);
        route.setTopSpeed(topSpeed);
    }

    private User requireOwner(String username) {
        return users.findById(username)
                .orElseThrow(() -> new ResourceNotFoundException("El propietario de la ruta no existe"));
    }

    private Route requireRouteForUpdate(Long id) {
        Route route = routes.findForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("La ruta no existe"));
        checkVisibility(route);
        return route;
    }

    private Route requireRoute(Long id) {
        Route route = routes.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("La ruta no existe"));
        checkVisibility(route);
        return route;
    }

    private void checkVisibility(Route route) {
        if (Boolean.TRUE.equals(route.getPrivateRoute()) && !route.getOwner().getUsername().equals(ResourceAccess.username())) {
            throw new ResourceNotFoundException("La ruta no existe");
        }
    }
}
