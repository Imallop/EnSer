package gal.usc.etse.es.motorhome.controller;

import io.swagger.v3.oas.annotations.Operation;

import gal.usc.etse.es.motorhome.model.dto.LoginRequest;
import gal.usc.etse.es.motorhome.model.dto.User;
import gal.usc.etse.es.motorhome.service.AuthenticationService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth")
public class AuthenticationController {
    private final AuthenticationService authenticationService;

    public AuthenticationController(AuthenticationService authenticationService) {
        this.authenticationService = authenticationService;
    }

    @Operation(security = {})
    @PostMapping("/login")
    public User login(@Valid @RequestBody LoginRequest request) {
        return authenticationService.login(request);
    }

}
