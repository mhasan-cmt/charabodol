package com.plantswap.admin;

import com.plantswap.common.Normalize;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Admin panel request/response records. Admins see emails; nothing here is ever public. */
public final class AdminDtos {

    private AdminDtos() {}

    @Schema(name = "AdminStats")
    public record Stats(long users, long suspendedUsers, long activeListings, long pendingArticles, long openReports,
            Map<String, Long> dealsByStatus) {}

    @Schema(name = "AdminUser")
    public record UserRow(UUID publicId, String displayName, String email, String role, String status, String area,
            long liveListings, long openReports, String signupIp, long sameIpAccounts, Instant createdAt) {}

    @Schema(name = "AdminListing")
    public record ListingRow(UUID publicId, String title, String type, String status, UUID ownerId, String ownerName,
            String ownerStatus, long openReports, Instant createdAt) {}

    /**
     * One report with enough context to judge it. {@code targetRef}: public id (user, listing, article,
     * deal) or numeric id (message, comment); {@code preview}: the reported text, when there is one.
     */
    @Schema(name = "AdminReport")
    public record ReportRow(long id, String targetType, String targetRef, String targetLink, String preview,
            UUID targetOwnerId, String targetOwnerName, String reason, String details, UUID reporterId,
            String reporterName, String status, String resolutionNote, Instant createdAt, Instant handledAt) {}

    @Schema(name = "AdminReportAction")
    public record ReportAction(@NotNull @Pattern(regexp = "DISMISS|REMOVE_CONTENT|SUSPEND_USER") String action,
            @Size(max = 1000) String note) {
        public ReportAction {
            note = Normalize.text(note);
        }
    }

    // ---- master data ----

    @Schema(name = "AdminArea")
    public record Area(Long id, @NotBlank @Size(max = 60) @Pattern(regexp = "[a-z0-9-]+") String slug,
            @NotBlank @Size(max = 100) String nameBn, @NotBlank @Size(max = 100) String nameEn,
            @NotNull @Pattern(regexp = "NORTH|SOUTH|EAST|WEST|CENTRAL") String zone, int sortOrder, boolean active) {}

    @Schema(name = "AdminSpecies")
    public record Species(Long id, @NotBlank @Size(max = 60) @Pattern(regexp = "[a-z0-9-]+") String slug,
            @NotBlank @Size(max = 100) String nameBn, @NotBlank @Size(max = 100) String nameEn,
            @Size(max = 150) String scientificName,
            @NotNull @Pattern(regexp = "EASY|MODERATE|EXPERT") String careLevelDefault, boolean active) {}

    @Schema(name = "AdminArticleCategory")
    public record Category(Long id, @NotBlank @Size(max = 60) @Pattern(regexp = "[a-z0-9-]+") String slug,
            @NotBlank @Size(max = 100) String nameBn, @NotBlank @Size(max = 100) String nameEn) {}
}
