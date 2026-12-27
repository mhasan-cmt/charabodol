package com.plantswap.admin;

import com.plantswap.common.Normalize;
import com.plantswap.common.PageResponse;
import com.plantswap.listing.domain.ListingEnums;
import com.plantswap.user.domain.UserStatus;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Admin panel API (🛡 in API.md). Articles and comment hiding live in AdminArticleController. */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

    private final AdminService admin;
    private final AdminReportService reports;
    private final AdminMasterDataService masterData;

    public AdminController(AdminService admin, AdminReportService reports, AdminMasterDataService masterData) {
        this.admin = admin;
        this.reports = reports;
        this.masterData = masterData;
    }

    @GetMapping("/stats")
    public AdminDtos.Stats stats(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt) {
        return admin.stats(user(jwt));
    }

    // ---- reports ----

    @GetMapping("/reports")
    public PageResponse<AdminDtos.ReportRow> reports(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "OPEN") AdminReportService.Status status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return reports.queue(user(jwt), status, page, size);
    }

    @PostMapping("/reports/{id}/action")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void act(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable long id,
            @Valid @RequestBody AdminDtos.ReportAction req) {
        reports.act(user(jwt), id, req);
    }

    // ---- people ----

    @GetMapping("/users")
    public PageResponse<AdminDtos.UserRow> users(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String q, @RequestParam(required = false) UserStatus status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return admin.users(user(jwt), Normalize.text(q), status, page, size);
    }

    @PostMapping("/users/{id}/suspend")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void suspend(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        admin.suspend(user(jwt), id);
    }

    @PostMapping("/users/{id}/unsuspend")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unsuspend(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        admin.unsuspend(user(jwt), id);
    }

    // ---- listings ----

    @GetMapping("/listings")
    public PageResponse<AdminDtos.ListingRow> listings(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String q, @RequestParam(required = false) ListingEnums.Status status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return admin.listings(user(jwt), Normalize.text(q), status, page, size);
    }

    @PostMapping("/listings/{id}/remove")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeListing(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        admin.removeListing(user(jwt), id);
    }

    // ---- master data ----

    @GetMapping("/areas")
    public List<AdminDtos.Area> areas(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt) {
        return masterData.areas(user(jwt));
    }

    @PostMapping("/areas")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminDtos.Area createArea(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody AdminDtos.Area req) {
        return masterData.saveArea(user(jwt), null, req);
    }

    @PutMapping("/areas/{id}")
    public AdminDtos.Area updateArea(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable long id,
            @Valid @RequestBody AdminDtos.Area req) {
        return masterData.saveArea(user(jwt), id, req);
    }

    @GetMapping("/species")
    public List<AdminDtos.Species> species(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt) {
        return masterData.species(user(jwt));
    }

    @PostMapping("/species")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminDtos.Species createSpecies(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody AdminDtos.Species req) {
        return masterData.saveSpecies(user(jwt), null, req);
    }

    @PutMapping("/species/{id}")
    public AdminDtos.Species updateSpecies(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id, @Valid @RequestBody AdminDtos.Species req) {
        return masterData.saveSpecies(user(jwt), id, req);
    }

    @GetMapping("/article-categories")
    public List<AdminDtos.Category> categories(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt) {
        return masterData.categories(user(jwt));
    }

    @PostMapping("/article-categories")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminDtos.Category createCategory(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody AdminDtos.Category req) {
        return masterData.saveCategory(user(jwt), null, req);
    }

    @PutMapping("/article-categories/{id}")
    public AdminDtos.Category updateCategory(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id, @Valid @RequestBody AdminDtos.Category req) {
        return masterData.saveCategory(user(jwt), id, req);
    }

    @DeleteMapping("/article-categories/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCategory(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        masterData.deleteCategory(user(jwt), id);
    }

    private static UUID user(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
