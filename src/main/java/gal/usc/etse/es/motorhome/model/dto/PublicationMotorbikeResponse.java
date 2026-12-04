package gal.usc.etse.es.motorhome.model.dto;

import gal.usc.etse.es.motorhome.model.entity.Motorbike;

public record PublicationMotorbikeResponse(Long id, String brand, String model, Integer year, byte[] photo) {
    public static PublicationMotorbikeResponse from(Motorbike motorbike) {
        return new PublicationMotorbikeResponse(motorbike.getId(), motorbike.getBrand(), motorbike.getModel(),
                motorbike.getYear(), motorbike.getPhoto());
    }
}
