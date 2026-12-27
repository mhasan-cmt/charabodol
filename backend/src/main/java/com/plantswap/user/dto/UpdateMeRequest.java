package com.plantswap.user.dto;

import com.plantswap.common.Normalize;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * PATCH semantics: a null field is left unchanged. For bio and phone an empty string clears the value
 * (kept as "" here so it stays distinguishable from "absent").
 */
public record UpdateMeRequest(
        @Size(min = 1, max = 50) String displayName,
        @Size(max = 300) String bio,
        Long areaId,
        @Pattern(regexp = "^$|01[3-9]\\d{8}") String phone,
        @Pattern(regexp = "bn|en") String locale) {

    public UpdateMeRequest {
        displayName = displayName == null ? null : displayName.trim();
        bio = bio == null ? null : bio.trim();
        if (phone != null) {
            String p = Normalize.phone(phone); // EC28: ০১৭… → 017…
            phone = p == null ? "" : p;
        }
    }
}
