package gal.usc.etse.es.motorhome.controller;

import gal.usc.etse.es.motorhome.model.dto.*;
import gal.usc.etse.es.motorhome.service.ProfileService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Profiles", description = "Perfiles, seguimiento y contenido guardado")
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

    @PutMapping("/me/photo")
    public ProfileResponse photo(@Valid @RequestBody ProfilePhotoRequest request) {
        return profiles.photo(request);
    }

    @GetMapping("/{username}/followers")
    public Page<ProfileResponse> followers(@PathVariable String username,
            @PageableDefault(size = 20, sort = "username") Pageable pageable) {
        return profiles.followers(username, pageable);
    }

    @GetMapping("/{username}/following")
    public Page<ProfileResponse> following(@PathVariable String username,
            @PageableDefault(size = 20, sort = "username") Pageable pageable) {
        return profiles.following(username, pageable);
    }

    @GetMapping("/{username}/follow")
    public FollowResponse followStatus(@PathVariable String username) {
        return profiles.followStatus(username);
    }

    @PutMapping("/{username}/follow")
    public FollowResponse follow(@PathVariable String username) {
        return profiles.follow(username, true);
    }

    @DeleteMapping("/{username}/follow")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unfollow(@PathVariable String username) {
        profiles.follow(username, false);
    }

    @GetMapping("/me/feed")
    public Page<PublicationResponse> feed(
            @PageableDefault(size = 10, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return profiles.feed(pageable);
    }

    @GetMapping("/me/following-routes")
    public Page<RouteResponse> followingRoutes(
            @PageableDefault(size = 12, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return profiles.followingRoutes(pageable);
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

    @GetMapping("/me/saved-publications")
    public Page<PublicationResponse> savedPublications(
            @PageableDefault(size = 12) Pageable pageable) {
        return profiles.savedPublications(pageable);
    }

    @PutMapping("/me/saved-publications/{publicationId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void savePublication(@PathVariable Long publicationId) {
        profiles.savePublication(publicationId);
    }

    @DeleteMapping("/me/saved-publications/{publicationId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeSavedPublication(@PathVariable Long publicationId) {
        profiles.removeSavedPublication(publicationId);
    }

    @GetMapping("/me/saved-routes")
    public Page<RouteResponse> savedRoutes(@PageableDefault(size = 12) Pageable pageable) {
        return profiles.savedRoutes(pageable);
    }

    @PutMapping("/me/saved-routes/{routeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void saveRoute(@PathVariable Long routeId) {
        profiles.saveRoute(routeId);
    }

    @DeleteMapping("/me/saved-routes/{routeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeSavedRoute(@PathVariable Long routeId) {
        profiles.removeSavedRoute(routeId);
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
