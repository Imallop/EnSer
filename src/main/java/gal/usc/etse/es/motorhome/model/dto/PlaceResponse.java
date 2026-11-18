package gal.usc.etse.es.motorhome.model.dto;

import gal.usc.etse.es.motorhome.model.entity.*;

public record PlaceResponse(Long id, Long locationId, PlaceType type, String name,
                            String description, Double latitude, Double longitude) {
    public static PlaceResponse from(SavedPlace saved) {
        return new PlaceResponse(saved.getId(), saved.getPlace().getId(), saved.getType(),
                saved.getName(), saved.getDescription(), saved.getPlace().getLatitude(), saved.getPlace().getLongitude());
    }
}
