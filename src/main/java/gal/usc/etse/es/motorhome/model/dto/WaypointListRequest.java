package gal.usc.etse.es.motorhome.model.dto;
import jakarta.validation.constraints.*;
import java.util.List;
public record WaypointListRequest(@NotNull @Size(max=500) List<@NotNull @Positive Long> placeIds) {}
