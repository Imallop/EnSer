package gal.usc.etse.es.motorhome.model.dto;
import jakarta.validation.constraints.*;
public record PasswordRequest(@NotBlank String currentPassword, @NotBlank @Size(min=8, max=128) String newPassword) {}
