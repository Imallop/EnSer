package gal.usc.etse.es.motorhome.configuration;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeIn;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Contact;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.info.License;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.security.SecuritySchemes;
import io.swagger.v3.oas.annotations.servers.Server;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;

@Configuration
@SecuritySchemes({
        @SecurityScheme(
                type = SecuritySchemeType.HTTP,
                name = "jwt",
                description = "Standard JWT token authentication",
                in = SecuritySchemeIn.HEADER,
                paramName = HttpHeaders.AUTHORIZATION,
                scheme = "Bearer",
                bearerFormat = "JWT"
        )
})

@OpenAPIDefinition(
        info = @Info(
                title = "Motorhome API",
                description = "API REST para la gestión de rutas, publicaciones y perfiles de Motorhome.",
                summary = """
                            Autenticación con correo/contraseña mediante JWT Bearer. Los endpoints de auth/registro son públicos.
                            Los refresh tokens permiten renovar la sesión. Salvo endpoints públicos, se requiere autenticación y,
                            en operaciones de modificación, ser propietario del recurso.
                            Versionado opcional: cabecera `API-Version`, parámetro `version` o media type `v` (por defecto `1.0`).
                        """,
                contact = @Contact(
                        name = "Iago Mallo pena",
                        email = "iago.mallo.pena@rai.usc.es"
                ),
                license = @License(
                        name = "Apache 2.0",
                        identifier = "Apache-2.0",
                        url = "https://spdx.org/licenses/Apache-2.0.html"
                ),
                version = "0.1.0"
        ),
        servers = {
                @Server(
                        url = "http://localhost:8080",
                        description = "API para desenvolvemento"
                )
        },
        security = {
                @SecurityRequirement(
                        name = "jwt"
                ),
        }
)
public class OASConfiguration {
}
