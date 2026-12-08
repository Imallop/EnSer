package gal.usc.etse.es.motorhome.controller;

import gal.usc.etse.es.motorhome.model.dto.AddressResponse;
import gal.usc.etse.es.motorhome.service.AddressService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Size;
import org.springframework.http.ProblemDetail;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "Addresses", description = "Búsqueda de direcciones")
@RestController
@Validated
@RequestMapping("/addresses")
public class AddressController {
    private final AddressService addresses;

    public AddressController(AddressService addresses) {
        this.addresses = addresses;
    }

    @Operation(summary = "Buscar direcciones", description = "Geocodifica una dirección de texto. La consulta debe tener entre 3 y 200 caracteres.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Resultados de búsqueda"),
            @ApiResponse(responseCode = "400", description = "Consulta inválida", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "429", description = "Demasiadas peticiones", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "502", description = "Error del servicio de geocodificación", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping
    public List<AddressResponse> search(@Parameter(description = "Texto de dirección a buscar") @RequestParam @Size(min = 3, max = 200) String q) {
        return addresses.search(q);
    }
}
