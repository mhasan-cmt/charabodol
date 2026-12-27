package com.plantswap.auth.dto;

/** The refresh token travels only in the httpOnly cookie, never in the body. */
public record TokenResponse(String accessToken, long expiresIn) {}
