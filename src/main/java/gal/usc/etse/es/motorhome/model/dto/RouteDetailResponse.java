package gal.usc.etse.es.motorhome.model.dto;

import java.util.List;
public record RouteDetailResponse(RouteResponse route, List<RouteWaypointResponse> waypoints) { }
