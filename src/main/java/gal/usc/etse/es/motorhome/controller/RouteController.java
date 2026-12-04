package gal.usc.etse.es.motorhome.controller;

import gal.usc.etse.es.motorhome.model.dto.*;
import gal.usc.etse.es.motorhome.service.RouteService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/routes")
public class RouteController {
    private final RouteService service;

    public RouteController(RouteService service) {
        this.service = service;
    }

    @PostMapping("/preview")
    public RouteCalculationResponse preview(@Valid @RequestBody RoutePreviewRequest request) {
        return service.preview(request);
    }

    @PostMapping
    public ResponseEntity<RouteResponse> create(@Valid @RequestBody RouteRequest request) {
        RouteResponse response = service.create(request);
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(response.id())
                .toUri();
        return ResponseEntity.created(location).body(response);
    }

    @GetMapping
    public Page<RouteResponse> list(@PageableDefault(size = 20, sort = "id") Pageable pageable,
            @RequestParam(defaultValue="") String q) {
        return q.isBlank() ? service.list(pageable) : service.search(q, pageable);
    }

    @GetMapping("/{id}")
    public RouteResponse findById(@PathVariable Long id) {
        return service.findById(id);
    }

    @GetMapping("/{id}/detail")
    public RouteDetailResponse detail(@PathVariable Long id) { return service.detail(id); }

    @PostMapping("/{id}/calculate")
    public RouteResponse calculate(@PathVariable Long id) { return service.calculate(id); }

    @GetMapping("/{id}/geometry")
    public ResponseEntity<RouteGeometryResponse> geometry(@PathVariable Long id) {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("application/geo+json")).body(service.geometry(id));
    }

    @GetMapping("/{id}/publications")
    public Page<PublicationResponse> publications(@PathVariable Long id,
            @PageableDefault(size = 20, sort = "id") Pageable pageable) { return service.publications(id, pageable); }

    @PutMapping("/{id}")
    public RouteResponse update(@PathVariable Long id, @Valid @RequestBody RouteRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }

}
