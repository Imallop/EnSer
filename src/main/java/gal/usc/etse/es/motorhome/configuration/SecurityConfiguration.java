package gal.usc.etse.es.motorhome.configuration;

import gal.usc.etse.es.motorhome.filter.JWTFilter;
import gal.usc.etse.es.motorhome.filter.RateLimitingFilter;
import gal.usc.etse.es.motorhome.service.RateLimitingService;
import org.springframework.beans.factory.annotation.Qualifier;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Configuration
@EnableMethodSecurity
public class SecurityConfiguration {
        @Bean
        public SecurityFilterChain securityFilterChain(HttpSecurity http, JWTFilter jwtFilter,
                        RateLimitingService rateLimitingService,
                        @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver)
                        throws Exception {
                RateLimitingFilter rateLimitingFilter = new RateLimitingFilter(rateLimitingService, exceptionResolver);

                return http
                                .authorizeHttpRequests(authorize -> authorize
                                                .dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ERROR)
                                                .permitAll()
                                                .requestMatchers(org.springframework.http.HttpMethod.POST,
                                                                "/auth/login", "/auth/register", "/auth/refresh",
                                                                "/auth/logout")
                                                .permitAll()
                                                .requestMatchers("/", "/index.html", "/css/**", "/js/**", "/images/**",
                                                                "/favicon.ico")
                                                .permitAll()
                                                .requestMatchers("/docs/**").permitAll()
                                                .requestMatchers("/actuator/health",
                                                                "/swagger-ui.html", "/swagger-ui/**",
                                                                "/v3/api-docs/**", "/scalar/**")
                                                .permitAll()
                                                .anyRequest().authenticated())
                                .exceptionHandling(errors -> errors.authenticationEntryPoint(
                                                (request, response, exception) -> response.setStatus(401)))
                                .csrf(AbstractHttpConfigurer::disable)
                                .addFilterAfter(jwtFilter, BasicAuthenticationFilter.class)
                                .addFilterAfter(rateLimitingFilter, JWTFilter.class)
                                .sessionManagement(session -> session
                                                .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                                .build();
        }
}
