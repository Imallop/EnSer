package gal.usc.etse.es.motorhome.model.dto;

import jakarta.validation.constraints.*;

public record RouteRequest(
        @NotBlank @Size(max = 255) String name,
        @Size(max = 2000) String description,
        @NotNull Boolean privateRoute,
        @DecimalMin("0") @DecimalMax("1") Double useHighways,
        @DecimalMin("0") @DecimalMax("1") Double useTolls,
        @DecimalMin("0") @DecimalMax("1") Double useTrails,
        @DecimalMin("0") @DecimalMax("1") Double useCurvature,
        @DecimalMin("0") @DecimalMax("1") Double useLivingStreets,
        @DecimalMin("0") @DecimalMax("1") Double useTracks,
        @DecimalMin("0") @DecimalMax("1") Double useFerry,
        @Min(10) @Max(252) Integer topSpeed) {
    public RouteRequest(String name, String description, Boolean privateRoute, Double highways, Double tolls, Double trails) {
        this(name, description, privateRoute, highways, tolls, trails, null, null, null, null, null);
    }
}
