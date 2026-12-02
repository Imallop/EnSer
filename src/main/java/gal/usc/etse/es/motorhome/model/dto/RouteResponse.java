package gal.usc.etse.es.motorhome.model.dto;

import gal.usc.etse.es.motorhome.model.entity.Route;
import java.time.LocalDateTime;

public record RouteResponse(Long id, String ownerUsername, String name, String description,
        Double distanceKm, Double durationSeconds, LocalDateTime createdAt, boolean privateRoute,
        String costing, double useHighways, double useTolls, double useTrails,
        boolean calculated, LocalDateTime calculatedAt, double useCurvature, double useLivingStreets,
        double useTracks, double useFerry, int topSpeed) {
    public static RouteResponse from(Route route) {
        return new RouteResponse(route.getId(), route.getOwner().getUsername(), route.getName(),
                route.getDescription(), route.getDistanceKm(), route.getDurationSeconds(), route.getCreatedAt(),
                Boolean.TRUE.equals(route.getPrivateRoute()), "motorcycle",
                route.getUseHighways() == null ? 0.5 : route.getUseHighways(),
                route.getUseTolls() == null ? 0.5 : route.getUseTolls(),
                route.getUseTrails() == null ? 0.0 : route.getUseTrails(),
                route.getCalculatedAt() != null, route.getCalculatedAt(),
                route.getUseCurvature() == null ? 0.5 : route.getUseCurvature(),
                route.getUseLivingStreets() == null ? 0.1 : route.getUseLivingStreets(),
                route.getUseTracks() == null ? 0.0 : route.getUseTracks(),
                route.getUseFerry() == null ? 0.0 : route.getUseFerry(),
                route.getTopSpeed() == null ? 90 : route.getTopSpeed());
    }
}
