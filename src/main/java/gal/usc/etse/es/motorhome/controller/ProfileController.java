package gal.usc.etse.es.motorhome.controller;

import gal.usc.etse.es.motorhome.model.dto.*;
import gal.usc.etse.es.motorhome.service.ProfileService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@Validated
@RequestMapping("/users")
public class ProfileController {
    private final ProfileService profiles;

    public ProfileController(ProfileService profiles) {
        this.profiles = profiles;
    }

    @GetMapping
    public Page<ProfileResponse> search(@RequestParam(defaultValue = "") @Size(max = 100) String q,
            @PageableDefault(size = 20, sort = "username") Pageable pageable) {
        return profiles.search(q, pageable);
    }

    @GetMapping("/me")
    public ProfileResponse me() {
        return profiles.me();
    }

    @PutMapping("/me")
    public ProfileResponse update(@Valid @RequestBody ProfileRequest request) {
        return profiles.update(request);
    }

    @PutMapping("/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void password(@Valid @RequestBody PasswordRequest request) {
        profiles.changePassword(request);
    }

    @GetMapping("/{username}")
    public ProfileResponse get(@PathVariable String username) {
        return profiles.get(username);
    }

    @GetMapping("/{username}/publications")
    public Page<PublicationResponse> publications(@PathVariable String username,
            @PageableDefault(size = 12, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return profiles.publications(username, pageable);
    }

    @GetMapping("/{username}/routes")
    public Page<RouteResponse> routes(@PathVariable String username,
            @PageableDefault(size = 12, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return profiles.routes(username, pageable);
    }

    @GetMapping("/{username}/motorbikes")
    public Page<MotorbikeResponse> motorbikes(@PathVariable String username,
            @PageableDefault(size = 12, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return profiles.motorbikes(username, pageable);
    }
}
