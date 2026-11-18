package gal.usc.etse.es.motorhome.model.dto;

import jakarta.validation.constraints.*;

public record RouteWaypointRequest(@NotNull @Positive Long placeId, @PositiveOrZero Integer position) { }
