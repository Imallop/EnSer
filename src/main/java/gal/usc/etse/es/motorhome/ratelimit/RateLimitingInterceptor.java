package gal.usc.etse.es.motorhome.ratelimit;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import gal.usc.etse.es.motorhome.exception.RateLimitExceededException;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

@Component
public class RateLimitingInterceptor implements HandlerInterceptor {
    private final Cache<String, Bucket> cache = Caffeine.newBuilder()
            .maximumSize(100_000)
            .expireAfterAccess(Duration.ofHours(2))
            .build();

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod handlerMethod))
            return true;

        RateLimited methodConfig = handlerMethod.getMethodAnnotation(RateLimited.class);
        RateLimited config = (methodConfig != null)
                ? methodConfig
                : handlerMethod.getBeanType().getAnnotation(RateLimited.class);
        if (config == null)
            return true;

        String key = RateLimitClientKey.fromRequest(request) + ":" + handlerMethod.getMethod().toGenericString();
        Bucket bucket = cache.get(key, k -> Bucket.builder()
                .addLimit(Bandwidth.builder()
                        .capacity(config.capacity())
                        .refillGreedy(config.refillTokens(), Duration.of(config.refillDuration(), config.refillUnit()))
                        .build())
                .build());
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
        if (probe.isConsumed()) {
            response.addHeader("X-Rate-Limit-Remaining", String.valueOf(probe.getRemainingTokens()));
            return true;
        }

        long waitSeconds = Math.max(1, TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill()));
        response.addHeader("Retry-After", String.valueOf(waitSeconds));
        throw new RateLimitExceededException(
                "Demasiadas peticiones a este recurso. Inténtalo de nuevo en " + waitSeconds + "s.",
                waitSeconds);
    }
}
