package com.plantswap.auth.dto;

import com.plantswap.common.Normalize;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record ResetPasswordRequest(
        @NotBlank @Email String email,
        @NotBlank @Pattern(regexp = "[0-9]{6}") String code,
        @PasswordPolicy String newPassword) {

    public ResetPasswordRequest {
        email = Normalize.email(email);
        code = Normalize.text(Normalize.digits(code));
    }
}
