package gal.usc.etse.es.motorhome.ratelimit;

import java.lang.annotation.*;
import java.time.temporal.ChronoUnit;

@Target({ ElementType.METHOD, ElementType.TYPE })
@Retention(RetentionPolicy.RUNTIME)
public @interface RateLimited {
    long capacity() default 60;

    long refillTokens() default 60;

    long refillDuration() default 1;

    ChronoUnit refillUnit() default ChronoUnit.MINUTES;
}
