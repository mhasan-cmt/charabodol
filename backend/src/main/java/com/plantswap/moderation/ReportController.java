package com.plantswap.moderation;

import com.plantswap.auth.security.RequiresVerifiedEmail;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {

    private final ReportService reports;

    public ReportController(ReportService reports) {
        this.reports = reports;
    }

    @PostMapping
    @RequiresVerifiedEmail
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void create(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ReportService.Create req) {
        reports.create(UUID.fromString(jwt.getSubject()), req);
    }
}
