package com.plantswap.common;

import org.springframework.http.HttpStatus;

/**
 * Domain error carrying a stable {@code code} (e.g. {@code DEAL_INVALID_TRANSITION}).
 * The frontend translates the code; the backend never sends user-facing text.
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public ApiException(HttpStatus status, String code) {
        super(code);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
