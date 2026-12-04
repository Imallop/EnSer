package gal.usc.etse.es.motorhome.model.dto;

public record RouteCalculationResponse(double distanceKm, double durationSeconds, RouteGeometryResponse geometry) {
}
