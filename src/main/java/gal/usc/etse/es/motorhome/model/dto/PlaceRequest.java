package gal.usc.etse.es.motorhome.model.dto;

import gal.usc.etse.es.motorhome.model.entity.PlaceType;
import jakarta.validation.constraints.*;

public record PlaceRequest(
        @NotNull @DecimalMin("-90") @DecimalMax("90") Double latitude,
        @NotNull @DecimalMin("-180") @DecimalMax("180") Double longitude,
        @NotNull PlaceType type,
        @Size(max = 255) String name,
        @Size(max = 1000) String description) { }
