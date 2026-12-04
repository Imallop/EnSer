package gal.usc.etse.es.motorhome.controller;

import gal.usc.etse.es.motorhome.model.dto.*;
import gal.usc.etse.es.motorhome.service.RegistrationService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.net.URI;

@RestController
public class RegistrationController {
    private final RegistrationService registration;

    public RegistrationController(RegistrationService registration) {
        this.registration = registration;
    }

    @io.swagger.v3.oas.annotations.Operation(security = {})
    @PostMapping("/auth/register")
    public ResponseEntity<ProfileResponse> register(@Valid @RequestBody RegisterRequest request) {
        ProfileResponse profile = registration.register(request);
        return ResponseEntity.created(URI.create("/users/" + profile.username())).body(profile);
    }
}
