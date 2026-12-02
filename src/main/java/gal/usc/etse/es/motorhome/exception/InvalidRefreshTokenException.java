package gal.usc.etse.es.motorhome.exception;

import org.springframework.security.core.AuthenticationException;

public class InvalidRefreshTokenException extends AuthenticationException {
    public InvalidRefreshTokenException() {
        super("Refresh token inválido o caducado");
    }
}
