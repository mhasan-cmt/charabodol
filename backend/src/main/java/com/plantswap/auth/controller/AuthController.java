package com.plantswap.auth.controller;

import com.plantswap.auth.dto.EmailRequest;
import com.plantswap.auth.dto.LoginRequest;
import com.plantswap.auth.dto.RegisterRequest;
import com.plantswap.auth.dto.ResetPasswordRequest;
import com.plantswap.auth.dto.TokenResponse;
import com.plantswap.auth.dto.VerifyEmailRequest;
import com.plantswap.auth.service.AuthService;
import com.plantswap.auth.service.TokenService.Tokens;
import com.plantswap.common.config.AppProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    static final String REFRESH_COOKIE = "refresh_token";
    static final String COOKIE_PATH = "/api/v1/auth";

    private final AuthService auth;
    private final AppProperties app;

    public AuthController(AuthService auth, AppProperties app) {
        this.auth = auth;
        this.app = app;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void register(@Valid @RequestBody RegisterRequest req, HttpServletRequest http) {
        auth.register(req, http.getRemoteAddr());
    }

    @PostMapping("/verify-email")
    public ResponseEntity<TokenResponse> verifyEmail(@Valid @RequestBody VerifyEmailRequest req,
            @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String userAgent) {
        return withRefreshCookie(auth.verifyEmail(req, userAgent));
    }

    @PostMapping("/resend-otp")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void resendOtp(@Valid @RequestBody EmailRequest req, HttpServletRequest http) {
        auth.resendVerification(req.email(), http.getRemoteAddr());
    }

    @PostMapping("/login")
    public ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest req,
            @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String userAgent) {
        return withRefreshCookie(auth.login(req, userAgent));
    }

    @PostMapping("/refresh")
    public ResponseEntity<TokenResponse> refresh(@CookieValue(name = REFRESH_COOKIE, required = false) String refresh,
            @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String userAgent) {
        return withRefreshCookie(auth.refresh(refresh, userAgent));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@CookieValue(name = REFRESH_COOKIE, required = false) String refresh) {
        auth.logout(refresh);
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO)).build();
    }

    @PostMapping("/forgot-password")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void forgotPassword(@Valid @RequestBody EmailRequest req, HttpServletRequest http) {
        auth.forgotPassword(req.email(), http.getRemoteAddr());
    }

    @PostMapping("/reset-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@Valid @RequestBody ResetPasswordRequest req) {
        auth.resetPassword(req);
    }

    private ResponseEntity<TokenResponse> withRefreshCookie(Tokens t) {
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie(t.refreshToken(), app.jwt().refreshTtl()))
                .body(new TokenResponse(t.accessToken(), t.expiresIn()));
    }

    /** httpOnly so scripts can't read it; scoped to /api/v1/auth so it isn't sent anywhere else. */
    private String cookie(String value, Duration maxAge) {
        return ResponseCookie.from(REFRESH_COOKIE, value)
                .httpOnly(true)
                .secure(app.cookieSecure())
                .sameSite("Lax")
                .path(COOKIE_PATH)
                .maxAge(maxAge)
                .build()
                .toString();
    }
}
