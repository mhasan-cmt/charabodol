package com.plantswap.auth.dto;

import com.plantswap.common.Normalize;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(@NotBlank @Email String email, @NotBlank @Size(max = 200) String password) {

    public LoginRequest {
        email = Normalize.email(email);
    }
}
