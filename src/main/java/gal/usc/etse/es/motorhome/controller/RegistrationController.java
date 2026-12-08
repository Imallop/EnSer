package gal.usc.etse.es.motorhome.controller;

import gal.usc.etse.es.motorhome.model.dto.*;
import gal.usc.etse.es.motorhome.ratelimit.RateLimited;
import gal.usc.etse.es.motorhome.service.RegistrationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.net.URI;
import java.time.temporal.ChronoUnit;

@Tag(name = "Auth", description = "Autenticación y sesión")
@RestController
public class RegistrationController {
    private final RegistrationService registration;

    public RegistrationController(RegistrationService registration) {
        this.registration = registration;
    }

    @Operation(summary = "Registrar usuario", security = {})
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Usuario creado"),
            @ApiResponse(responseCode = "400", description = "Datos inválidos", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Usuario o correo ya registrado", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "429", description = "Límite de peticiones excedido", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @RateLimited(capacity = 5, refillTokens = 5, refillDuration = 10, refillUnit = ChronoUnit.MINUTES)
    @PostMapping("/auth/register")
    public ResponseEntity<ProfileResponse> register(@Valid @RequestBody RegisterRequest request) {
        ProfileResponse profile = registration.register(request);
        return ResponseEntity.created(URI.create("/users/" + profile.username())).body(profile);
    }
}
