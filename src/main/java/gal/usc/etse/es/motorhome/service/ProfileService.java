package gal.usc.etse.es.motorhome.service;

import gal.usc.etse.es.motorhome.exception.BadRequestException;
import gal.usc.etse.es.motorhome.exception.ResourceNotFoundException;
import gal.usc.etse.es.motorhome.model.dto.*;
import gal.usc.etse.es.motorhome.model.entity.User;
import gal.usc.etse.es.motorhome.repository.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@PreAuthorize("isAuthenticated()")
@Transactional(readOnly = true)
public class ProfileService {
    private final UserRepository users;
    private final PublicationRepository publications;
    private final RouteRepository routes;
    private final MotorbikeRepository motorbikes;
    private final PasswordEncoder passwords;
    private final RefreshTokenRepository refreshTokens;

    public ProfileService(UserRepository users, PublicationRepository publications, RouteRepository routes,
            MotorbikeRepository motorbikes, PasswordEncoder passwords, RefreshTokenRepository refreshTokens) {
        this.users = users;
        this.publications = publications;
        this.routes = routes;
        this.motorbikes = motorbikes;
        this.passwords = passwords;
        this.refreshTokens = refreshTokens;
    }

    public Page<ProfileResponse> search(String query, Pageable pageable) {
        String q = query.strip();
        return users.findByUsernameContainingIgnoreCaseOrNameContainingIgnoreCase(q, q, pageable)
                .map(ProfileResponse::from);
    }

    public ProfileResponse get(String username) {
        return ProfileResponse.from(requireUser(username));
    }

    public ProfileResponse me() {
        return get(ResourceAccess.username());
    }

    @Transactional
    public ProfileResponse update(ProfileRequest request) {
        User user = requireUser(ResourceAccess.username());
        user.setName(request.name().strip());
        user.setDescription(request.description());
        return ProfileResponse.from(user);
    }

    @Transactional
    public void changePassword(PasswordRequest request) {
        User user = requireUser(ResourceAccess.username());
        if (!passwords.matches(request.currentPassword(), user.getPassword())) {
            throw new BadRequestException("Contraseña actual incorrecta");
        }
        user.setPassword(passwords.encode(request.newPassword()));
        refreshTokens.invalidateUser(user.getUsername());
    }

    public Page<PublicationResponse> publications(String username, Pageable pageable) {
        requireUser(username);
        return publications.findByAuthorUsername(username, pageable).map(PublicationResponse::from);
    }

    public Page<RouteResponse> routes(String username, Pageable pageable) {
        requireUser(username);
        return routes.findByOwnerVisible(username, ResourceAccess.username(), pageable).map(RouteResponse::from);
    }

    public Page<MotorbikeResponse> motorbikes(String username, Pageable pageable) {
        requireUser(username);
        return motorbikes.findByOwnerUsername(username, pageable).map(MotorbikeResponse::from);
    }

    @Transactional
    public ProfileResponse photo(ProfilePhotoRequest request) {
        PhotoValidation.validate(request.photo());
        User user = requireUser(ResourceAccess.username());
        user.setPhoto(request.photo());
        return ProfileResponse.from(user);
    }

    public Page<ProfileResponse> followers(String username, Pageable pageable) {
        requireUser(username);
        return users.findFollowerProfiles(username, pageable).map(ProfileResponse::from);
    }

    public Page<ProfileResponse> following(String username, Pageable pageable) {
        requireUser(username);
        return users.findFollowingProfiles(username, pageable).map(ProfileResponse::from);
    }

    public FollowResponse followStatus(String username) {
        User target = requireUser(username);
        User viewer = requireUser(ResourceAccess.username());
        return new FollowResponse(viewer.getFollowing().contains(target),
                users.countFollowers(username), target.getFollowing().size());
    }

    @Transactional
    public FollowResponse follow(String username, boolean follow) {
        String viewer = ResourceAccess.username();
        if (viewer.equals(username)) throw new BadRequestException("No puedes seguirte a ti mismo");
        User user = users.findForUpdate(viewer)
                .orElseThrow(() -> new ResourceNotFoundException("El usuario no existe"));
        User target = requireUser(username);
        if (follow) user.getFollowing().add(target);
        else user.getFollowing().remove(target);
        users.flush();
        return followStatus(username);
    }

    public Page<PublicationResponse> feed(Pageable pageable) {
        return publications.findFollowing(ResourceAccess.username(), pageable).map(PublicationResponse::from);
    }

    public Page<RouteResponse> followingRoutes(Pageable pageable) {
        return routes.findFollowing(ResourceAccess.username(), pageable).map(RouteResponse::from);
    }

    private User requireUser(String username) {
        return users.findById(username)
                .orElseThrow(() -> new ResourceNotFoundException("El usuario no existe"));
    }
}
