package gal.usc.etse.es.motorhome.model.dto;

import java.util.List;
/** GeoJSON: cada coordenada usa el orden [longitud, latitud]. */
public record RouteGeometryResponse(String type, List<List<Double>> coordinates) { }
