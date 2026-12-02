package gal.usc.etse.es.motorhome.model.dto;

import gal.usc.etse.es.motorhome.model.entity.Motorbike;

public record MotorbikeResponse(Long id, String ownerUsername, String brand, String model, Integer year, byte[] photo,
        Integer displacementCc, Double powerCv, Double weightKg, String category, String description) {
    public MotorbikeResponse(Long id, String ownerUsername, String brand, String model, Integer year, byte[] photo) {
        this(id, ownerUsername, brand, model, year, photo, null, null, null, null, null);
    }
    public MotorbikeResponse(Long id, String ownerUsername, String brand, String model, Integer year) {
        this(id, ownerUsername, brand, model, year, null);
    }
    public static MotorbikeResponse from(Motorbike motorbike) {
        return new MotorbikeResponse(motorbike.getId(), motorbike.getOwner().getUsername(),
                motorbike.getBrand(), motorbike.getModel(), motorbike.getYear(), motorbike.getPhoto(), motorbike.getDisplacementCc(),
                motorbike.getPowerCv(), motorbike.getWeightKg(), motorbike.getCategory(), motorbike.getDescription());
    }
}
