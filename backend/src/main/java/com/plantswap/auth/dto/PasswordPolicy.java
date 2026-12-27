package com.plantswap.auth.dto;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.nio.charset.StandardCharsets;

/**
 * At least 8 characters and at most 72 UTF-8 bytes (bcrypt's limit). A Bangla character is 3 bytes,
 * so a plain {@code @Size(max = 72)} would let long Bangla passwords crash the encoder.
 */
@Target({ElementType.FIELD, ElementType.RECORD_COMPONENT, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = PasswordPolicy.Validator.class)
public @interface PasswordPolicy {

    String message() default "PasswordPolicy";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<PasswordPolicy, String> {
        @Override
        public boolean isValid(String value, ConstraintValidatorContext ctx) {
            return value != null
                    && value.codePointCount(0, value.length()) >= 8
                    && value.getBytes(StandardCharsets.UTF_8).length <= 72;
        }
    }
}
