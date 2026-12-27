package com.plantswap.deal.controller;

import com.plantswap.auth.security.RequiresVerifiedEmail;
import com.plantswap.common.PageResponse;
import com.plantswap.deal.domain.DealEnums.Status;
import com.plantswap.deal.dto.DealRequests;
import com.plantswap.deal.dto.DealResponse;
import com.plantswap.deal.service.DealService;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Deal actions are ✅ (verified email). Reads are 🔒 and participant-only. */
@RestController
@RequestMapping("/api/v1")
public class DealController {

    private final DealService deals;

    public DealController(DealService deals) {
        this.deals = deals;
    }

    /** 201 when created; 200 with the original deal when the same {@code Idempotency-Key} is replayed (EC03). */
    @PostMapping("/deals")
    @RequiresVerifiedEmail
    public ResponseEntity<DealResponse> create(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody DealRequests.Create req, HttpServletRequest http) {
        var created = deals.create(user(jwt), req, idempotencyKey, http.getRemoteAddr());
        return ResponseEntity.status(created.replayed() ? HttpStatus.OK : HttpStatus.CREATED).body(created.deal());
    }

    @GetMapping("/me/deals")
    public PageResponse<DealResponse> mine(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) DealService.RoleFilter role,
            @RequestParam(required = false) Status status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return deals.mine(user(jwt), role, status, page, size);
    }

    @GetMapping("/deals/{id}")
    public DealResponse get(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return deals.get(user(jwt), id);
    }

    @GetMapping("/listings/{id}/deals")
    @RequiresVerifiedEmail
    public List<DealResponse> forListing(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return deals.forListing(user(jwt), id);
    }

    @PostMapping("/deals/{id}/accept")
    @RequiresVerifiedEmail
    public DealResponse accept(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return deals.accept(user(jwt), id);
    }

    @PostMapping("/deals/{id}/decline")
    @RequiresVerifiedEmail
    public DealResponse decline(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @Valid @RequestBody(required = false) DealRequests.Decline req) {
        return deals.decline(user(jwt), id, req == null ? null : req.reason());
    }

    @PostMapping("/deals/{id}/withdraw")
    @RequiresVerifiedEmail
    public DealResponse withdraw(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return deals.withdraw(user(jwt), id);
    }

    @PostMapping("/deals/{id}/cancel")
    @RequiresVerifiedEmail
    public DealResponse cancel(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @Valid @RequestBody DealRequests.Cancel req) {
        return deals.cancel(user(jwt), id, req.reason());
    }

    @PostMapping("/deals/{id}/handover")
    @RequiresVerifiedEmail
    public DealResponse proposeHandover(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @Valid @RequestBody DealRequests.Handover req) {
        return deals.proposeHandover(user(jwt), id, req);
    }

    @PostMapping("/deals/{id}/handover/confirm")
    @RequiresVerifiedEmail
    public DealResponse confirmHandover(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return deals.confirmHandover(user(jwt), id);
    }

    @PostMapping("/deals/{id}/confirm-received")
    @RequiresVerifiedEmail
    public DealResponse confirmReceived(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return deals.confirmReceived(user(jwt), id);
    }

    @PostMapping("/deals/{id}/report-problem")
    @RequiresVerifiedEmail
    public DealResponse reportProblem(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @Valid @RequestBody DealRequests.ReportProblem req) {
        return deals.reportProblem(user(jwt), id, req);
    }

    private static UUID user(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
