package gal.usc.etse.es.motorhome.model.dto;

import jakarta.validation.constraints.Size;

public record ProfilePhotoRequest(@Size(max = 2097152) byte[] photo) {}
