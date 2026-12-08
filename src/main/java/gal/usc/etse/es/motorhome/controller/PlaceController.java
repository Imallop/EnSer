package gal.usc.etse.es.motorhome.controller;

import gal.usc.etse.es.motorhome.model.dto.*;
import gal.usc.etse.es.motorhome.service.PlaceService;
import jakarta.validation.Valid;
import gal.usc.etse.es.motorhome.model.entity.PlaceType;
import java.util.Set;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.*;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@Tag(name = "Places", description = "Lugares guardados y puntos de interés")
@RestController
@RequestMapping("/places")
public class PlaceController {
    private final PlaceService places;
    public PlaceController(PlaceService places) { this.places = places; }
    @GetMapping
    public Page<PlaceResponse> list(
            @RequestParam(name = "type", required = false) Set<PlaceType> types,
            @PageableDefault(size = 20, sort = "id") Pageable pageable) {
        return places.list(types, pageable);
    }
    @GetMapping("/{id}")
    public PlaceResponse findById(@PathVariable Long id) { return places.findById(id); }
    @PostMapping
    public ResponseEntity<PlaceResponse> create(@Valid @RequestBody PlaceRequest request) {
        PlaceResponse response = places.create(request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(response.id()).toUri()).body(response);
    }
    @PutMapping("/{id}")
    public PlaceResponse update(@PathVariable Long id, @Valid @RequestBody PlaceRequest request) { return places.update(id, request); }
    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) { places.delete(id); }
}
