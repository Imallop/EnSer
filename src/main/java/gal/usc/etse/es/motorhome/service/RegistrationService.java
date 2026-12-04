package gal.usc.etse.es.motorhome.service;

import gal.usc.etse.es.motorhome.model.dto.*;
import gal.usc.etse.es.motorhome.model.entity.User;
import gal.usc.etse.es.motorhome.repository.UserRepository;
import gal.usc.etse.es.motorhome.exception.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RegistrationService {
    private final UserRepository users;
    private final PasswordEncoder passwords;

    public RegistrationService(UserRepository users, PasswordEncoder passwords) {
        this.users = users;
        this.passwords = passwords;
    }

    @Transactional
    public ProfileResponse register(RegisterRequest request) {
        String username = request.username();
        String email = request.email().strip().toLowerCase(java.util.Locale.ROOT);
        if (username.equalsIgnoreCase("me"))
            throw new BadRequestException("El nombre de usuario está reservado");
        if (request.password().getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
            throw new BadRequestException("La contraseña no puede superar 72 bytes");
        if (users.existsById(username) || users.existsByEmailIgnoreCase(email))
            throw new ResourceConflictException("El usuario o correo ya está registrado");
        return ProfileResponse.from(users.saveAndFlush(new User(username,
                passwords.encode(request.password()), request.name().strip(), email)));
    }
}
