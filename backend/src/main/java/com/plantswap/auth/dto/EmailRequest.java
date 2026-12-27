package com.plantswap.auth.dto;

import com.plantswap.common.Normalize;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record EmailRequest(@NotBlank @Email String email) {

    public EmailRequest {
        email = Normalize.email(email);
    }
}
