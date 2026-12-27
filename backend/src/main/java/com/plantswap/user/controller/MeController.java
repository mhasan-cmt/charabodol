package com.plantswap.user.controller;

import com.plantswap.user.dto.MeResponse;
import com.plantswap.user.dto.UpdateMeRequest;
import com.plantswap.user.service.AccountDeletionService;
import com.plantswap.user.service.UserService;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/me")
public class MeController {

    private final UserService users;
    private final AccountDeletionService deletion;

    public MeController(UserService users, AccountDeletionService deletion) {
        this.users = users;
        this.deletion = deletion;
    }

    /** EC41: password re-check, then everything personal is erased. The client should sign out locally. */
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody AccountDeletionService.Request req) {
        deletion.delete(UUID.fromString(jwt.getSubject()), req);
    }

    @GetMapping
    public MeResponse me(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt) {
        return users.me(UUID.fromString(jwt.getSubject()));
    }

    @PatchMapping
    public MeResponse update(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody UpdateMeRequest req) {
        return users.updateMe(UUID.fromString(jwt.getSubject()), req);
    }

    @PostMapping(path = "/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MeResponse avatar(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @RequestPart("file") MultipartFile file) throws IOException {
        return users.updateAvatar(UUID.fromString(jwt.getSubject()), file.getBytes());
    }
}
