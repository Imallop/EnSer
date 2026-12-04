package gal.usc.etse.es.motorhome.model.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;

public record RoutePreviewRequest(@NotNull @Valid RouteRequest route,
        @NotNull @Size(min = 2, max = 500) List<@NotNull @Valid Point> points) {
    public record Point(@NotNull @DecimalMin("-90") @DecimalMax("90") Double latitude,
            @NotNull @DecimalMin("-180") @DecimalMax("180") Double longitude, boolean stop) {}
}
