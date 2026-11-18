package gal.usc.etse.es.motorhome.model.dto;

import jakarta.validation.constraints.*;

public record RouteRequest(
        @NotBlank @Size(max = 255) String name,
        @Size(max = 2000) String description,
        @NotNull Boolean privateRoute,
        @DecimalMin("0") @DecimalMax("1") Double useHighways,
        @DecimalMin("0") @DecimalMax("1") Double useTolls,
        @DecimalMin("0") @DecimalMax("1") Double useTrails) { }
