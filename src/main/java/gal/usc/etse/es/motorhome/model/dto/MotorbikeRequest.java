package gal.usc.etse.es.motorhome.model.dto;

import jakarta.validation.constraints.*;

// El propietario se obtiene de la identidad autenticada.
public record MotorbikeRequest(
        @NotBlank String brand,
        @NotBlank String model,
        @NotNull @Min(1885) Integer year,
        @Size(max = 2097152) @io.swagger.v3.oas.annotations.media.Schema(description = "Foto en binario (JPEG, PNG o WebP), máximo 2 MB") byte[] photo,
        @Positive Integer displacementCc,
        @Positive Double powerCv,
        @Positive Double weightKg,
        @Size(max = 80) String category,
        @Size(max = 2000) String description) {
    public MotorbikeRequest(String brand, String model, Integer year, byte[] photo) {
        this(brand, model, year, photo, null, null, null, null, null);
    }
    public MotorbikeRequest(String brand, String model, Integer year) {
        this(brand, model, year, null);
    }
}
