package gal.usc.etse.es.motorhome.model.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

// El propietario se obtiene de la identidad autenticada.
public record MotorbikeRequest(
        @NotBlank String brand,
        @NotBlank String model,
        @NotNull @Min(1885) Integer year) { }
