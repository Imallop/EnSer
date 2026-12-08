package gal.usc.etse.es.motorhome.filter;

import gal.usc.etse.es.motorhome.exception.RateLimitExceededException;
import gal.usc.etse.es.motorhome.ratelimit.RateLimitClientKey;
import gal.usc.etse.es.motorhome.service.RateLimitingService;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

public class RateLimitingFilter extends OncePerRequestFilter {
    private final RateLimitingService rateLimitingService;
    private final HandlerExceptionResolver exceptionResolver;

    public RateLimitingFilter(RateLimitingService rateLimitingService, HandlerExceptionResolver exceptionResolver) {
        this.rateLimitingService = rateLimitingService;
        this.exceptionResolver = exceptionResolver;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return path.startsWith("/swagger-ui")
                || path.startsWith("/v3/api-docs")
                || path.startsWith("/scalar")
                || path.startsWith("/docs")
                || path.startsWith("/css/")
                || path.startsWith("/js/")
                || path.startsWith("/images/")
                || path.equals("/")
                || path.equals("/index.html")
                || path.equals("/favicon.ico")
                || path.equals("/actuator/health");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String key = RateLimitClientKey.fromRequest(request);
        Bucket bucket = rateLimitingService.resolveBucket(key);
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);

        if (probe.isConsumed()) {
            response.addHeader("X-Rate-Limit-Remaining", String.valueOf(probe.getRemainingTokens()));
            filterChain.doFilter(request, response);
            return;
        }

        long waitSeconds = Math.max(1, TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill()));
        response.addHeader("Retry-After", String.valueOf(waitSeconds));
        exceptionResolver.resolveException(request, response, null, new RateLimitExceededException(
                "Límite de peticiones excedido. Inténtalo de nuevo en " + waitSeconds + "s.", waitSeconds));
    }
}
