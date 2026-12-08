package gal.usc.etse.es.motorhome.controller;

import gal.usc.etse.es.motorhome.model.dto.*;
import gal.usc.etse.es.motorhome.ratelimit.RateLimited;
import gal.usc.etse.es.motorhome.service.RouteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

import java.time.temporal.ChronoUnit;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@Tag(name = "Routes", description = "Gestión y cálculo de rutas")
@RestController
@RequestMapping("/routes")
public class RouteController {
    private final RouteService service;

    public RouteController(RouteService service) {
        this.service = service;
    }

    @Operation(summary = "Previsualizar ruta", description = "Calcula una ruta sin persistirla.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Ruta calculada"),
            @ApiResponse(responseCode = "400", description = "Datos inválidos", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "429", description = "Límite de peticiones excedido", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "502", description = "Error del servicio de routing", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @RateLimited(capacity = 20, refillTokens = 20, refillDuration = 1, refillUnit = ChronoUnit.MINUTES)
    @PostMapping("/preview")
    public RouteCalculationResponse preview(@Valid @RequestBody RoutePreviewRequest request) {
        return service.preview(request);
    }

    @Operation(summary = "Crear ruta")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Ruta creada"),
            @ApiResponse(responseCode = "400", description = "Datos inválidos", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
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
            @RequestParam(defaultValue = "") String q) {
        return q.isBlank() ? service.list(pageable) : service.search(q, pageable);
    }

    @GetMapping("/{id}")
    public RouteResponse findById(@PathVariable Long id) {
        return service.findById(id);
    }

    @GetMapping("/{id}/detail")
    public RouteDetailResponse detail(@PathVariable Long id) {
        return service.detail(id);
    }

    @Operation(summary = "Calcular ruta", description = "Calcula y persiste distancia, duración y geometría. Solo propietario.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Ruta calculada"),
            @ApiResponse(responseCode = "403", description = "Sin permiso", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Ruta no encontrada", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "La ruta no se puede calcular con los puntos actuales", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "429", description = "Límite de peticiones excedido", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "502", description = "Error del servicio de routing", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @RateLimited(capacity = 10, refillTokens = 10, refillDuration = 1, refillUnit = ChronoUnit.MINUTES)
    @PostMapping("/{id}/calculate")
    public RouteResponse calculate(@PathVariable Long id) {
        return service.calculate(id);
    }

    @Operation(summary = "Obtener geometría GeoJSON", description = "Requiere que la ruta haya sido calculada previamente.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Geometría GeoJSON", content = @Content(mediaType = "application/geo+json", schema = @Schema(implementation = RouteGeometryResponse.class))),
            @ApiResponse(responseCode = "404", description = "Ruta no encontrada", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "La ruta aún no se ha calculado", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping(value = "/{id}/geometry", produces = "application/geo+json")
    public ResponseEntity<RouteGeometryResponse> geometry(@PathVariable Long id) {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("application/geo+json"))
                .body(service.geometry(id));
    }

    @GetMapping("/{id}/publications")
    public Page<PublicationResponse> publications(@PathVariable Long id,
            @PageableDefault(size = 20, sort = "id") Pageable pageable) {
        return service.publications(id, pageable);
    }

    @Operation(summary = "Actualizar ruta", description = "Solo propietario. Una ruta con publicaciones no puede pasar a privada.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Ruta actualizada"),
            @ApiResponse(responseCode = "400", description = "Datos inválidos", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "403", description = "Sin permiso", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Ruta no encontrada", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Conflicto de estado de la ruta", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PutMapping("/{id}")
    public RouteResponse update(@PathVariable Long id, @Valid @RequestBody RouteRequest request) {
        return service.update(id, request);
    }

    @Operation(summary = "Eliminar ruta", description = "Solo propietario.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Ruta eliminada"),
            @ApiResponse(responseCode = "403", description = "Sin permiso", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Ruta no encontrada", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }

}
