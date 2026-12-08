package gal.usc.etse.es.motorhome.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;

public record PublicationRequest(
        Long routeId,
        @NotBlank @Size(max=255) String title,
        @NotBlank @Size(max=5000) String content,
        @Size(max=2097152) @Schema(description = "Foto opcional en binario (JPEG, PNG o WebP), máximo 2 MB") byte[] photo,
        @Positive Long motorbikeId) {
    public PublicationRequest(Long routeId, String title, String content, byte[] photo) {
        this(routeId, title, content, photo, null);
    }
}
