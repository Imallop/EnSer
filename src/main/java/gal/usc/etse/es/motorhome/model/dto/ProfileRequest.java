package gal.usc.etse.es.motorhome.model.dto;
import jakarta.validation.constraints.*;
public record ProfileRequest(@NotBlank @Size(max=120) String name, @Size(max=500) String description) {}
