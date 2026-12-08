package gal.usc.etse.es.motorhome.configuration;

import gal.usc.etse.es.motorhome.ratelimit.RateLimitingInterceptor;

import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.config.annotation.ApiVersionConfigurer;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class APIConfiguration implements WebMvcConfigurer {
    private final RateLimitingInterceptor rateLimitInterceptor;

    public APIConfiguration(RateLimitingInterceptor rateLimitingInterceptor) {
        this.rateLimitInterceptor = rateLimitingInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(rateLimitInterceptor).addPathPatterns("/**");
    }

    @Override
    public void configureApiVersioning(ApiVersionConfigurer configurer) {
        configurer.useRequestHeader("API-Version");
        configurer.useQueryParam("version");
        configurer.useMediaTypeParameter(MediaType.ALL, "v");
        configurer.setDefaultVersion("1.0");
        configurer.setVersionRequired(false);
    }
}
