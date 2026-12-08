package gal.usc.etse.es.motorhome.controller;

import gal.usc.etse.es.motorhome.model.dto.*;
import gal.usc.etse.es.motorhome.service.RouteWaypointService;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import java.util.List;

@Tag(name = "Routes", description = "Gestión y cálculo de rutas")
@RestController
@RequestMapping("/routes/{id}/waypoints")
public class RouteWaypointController {
    private final RouteWaypointService waypoints;
    public RouteWaypointController(RouteWaypointService waypoints) { this.waypoints = waypoints; }
    @GetMapping
    public List<RouteWaypointResponse> list(@PathVariable Long id) { return waypoints.list(id); }
    @GetMapping("/{waypointId}")
    public RouteWaypointResponse findById(@PathVariable Long id, @PathVariable Long waypointId) {
        return waypoints.findById(id, waypointId);
    }
    @PostMapping
    public ResponseEntity<RouteWaypointResponse> create(@PathVariable Long id, @Valid @RequestBody RouteWaypointRequest request) {
        RouteWaypointResponse response = waypoints.create(id, request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{waypointId}")
                .buildAndExpand(response.id()).toUri()).body(response);
    }
    @PutMapping("/{waypointId}")
    public RouteWaypointResponse update(@PathVariable Long id, @PathVariable Long waypointId,
            @Valid @RequestBody RouteWaypointRequest request) { return waypoints.update(id, waypointId, request); }
    @DeleteMapping("/{waypointId}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, @PathVariable Long waypointId) { waypoints.delete(id, waypointId); }
    @PutMapping
    public List<RouteWaypointResponse> replace(@PathVariable Long id, @Valid @RequestBody WaypointListRequest request) {
        return waypoints.replace(id, request);
    }
    @PutMapping("/order")
    public List<RouteWaypointResponse> reorder(@PathVariable Long id, @Valid @RequestBody WaypointOrderRequest request) {
        return waypoints.reorder(id, request);
    }
}
