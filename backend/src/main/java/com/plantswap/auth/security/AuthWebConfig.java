package com.plantswap.auth.security;

import com.plantswap.auth.service.TokenService;
import com.plantswap.common.ApiException;
import com.plantswap.common.config.AppProperties;
import com.plantswap.common.ratelimit.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class AuthWebConfig implements WebMvcConfigurer {

    private final RateLimiter rateLimiter;
    private final AppProperties app;

    public AuthWebConfig(RateLimiter rateLimiter, AppProperties app) {
        this.rateLimiter = rateLimiter;
        this.app = app;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // EC16: 10/min/IP on credential endpoints. Refresh/logout excluded: they carry a 256-bit
        // token (nothing to brute-force) and run on every page load behind shared mobile NAT.
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) {
                rateLimiter.check("auth:" + req.getRemoteAddr(), app.rateLimit().authPerMinute(), Duration.ofMinutes(1));
                return true;
            }
        }).addPathPatterns("/api/v1/auth/**").excludePathPatterns("/api/v1/auth/refresh", "/api/v1/auth/logout");

        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) {
                if (handler instanceof HandlerMethod hm && requiresVerified(hm) && !emailVerified()) {
                    throw new ApiException(HttpStatus.FORBIDDEN, "AUTH_EMAIL_NOT_VERIFIED");
                }
                return true;
            }
        });
    }

    private static boolean requiresVerified(HandlerMethod hm) {
        return hm.hasMethodAnnotation(RequiresVerifiedEmail.class)
                || hm.getBeanType().isAnnotationPresent(RequiresVerifiedEmail.class);
    }

    private static boolean emailVerified() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof Jwt jwt
                && Boolean.TRUE.equals(jwt.getClaimAsBoolean(TokenService.CLAIM_EMAIL_VERIFIED));
    }
}
