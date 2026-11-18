package gal.usc.etse.es.motorhome.model.dto;

import gal.usc.etse.es.motorhome.model.entity.*;

public record RouteWaypointResponse(Long id, Long routeId, int position, Long locationId,
        Long placeId, PlaceType type, String name, String description, double latitude, double longitude) {
    public static RouteWaypointResponse from(RouteWaypoint waypoint, String viewer) {
        SavedPlace saved = waypoint.getSavedPlace();
        Place place = saved.getPlace();
        boolean visible = saved.getType() == PlaceType.PUBLIC_POI || saved.getOwner().getUsername().equals(viewer);
        return new RouteWaypointResponse(waypoint.getId(), waypoint.getRoute().getId(), waypoint.getPosition(),
                place.getId(), visible ? saved.getId() : null, visible ? saved.getType() : null,
                visible ? saved.getName() : null, visible ? saved.getDescription() : null,
                place.getLatitude(), place.getLongitude());
    }
}
