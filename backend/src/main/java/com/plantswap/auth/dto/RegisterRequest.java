package com.plantswap.auth.dto;

import com.plantswap.common.Normalize;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank @Size(max = 50) String name,
        @NotBlank @Email @Size(max = 254) String email,
        @PasswordPolicy String password,
        @NotNull Long areaId,
        @Pattern(regexp = "bn|en") String locale) {

    public RegisterRequest {
        name = Normalize.text(name);
        email = Normalize.email(email);
        locale = locale == null ? "bn" : locale;
    }
}
