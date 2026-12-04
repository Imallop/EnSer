package gal.usc.etse.es.motorhome.service;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

// Los servicios toman el usuario del contexto de seguridad para comprobar la propiedad.
final class ResourceAccess {
    private ResourceAccess() { }

    static String username() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new AuthenticationCredentialsNotFoundException("Es necesario iniciar sesión");
        }
        return authentication.getName();
    }

    static void requireOwner(String owner) {
        if (!username().equals(owner)) {
            throw new AccessDeniedException("No tienes permiso para modificar este recurso");
        }
    }
}
