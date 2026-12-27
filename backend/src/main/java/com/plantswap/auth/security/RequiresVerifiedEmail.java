package com.plantswap.auth.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Marks ✅ endpoints (API.md): caller's email must be verified, else 403 AUTH_EMAIL_NOT_VERIFIED. */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequiresVerifiedEmail {}
