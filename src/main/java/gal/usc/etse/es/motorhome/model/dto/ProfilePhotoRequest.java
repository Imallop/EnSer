package gal.usc.etse.es.motorhome.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

public record ProfilePhotoRequest(@Size(max = 2097152) @Schema(description = "Foto en binario (JPEG, PNG o WebP), máximo 2 MB") byte[] photo) {}
