package com.plantswap.listing;

import static org.assertj.core.api.Assertions.assertThat;

import com.drew.imaging.ImageMetadataReader;
import com.drew.metadata.exif.GpsDirectory;
import com.plantswap.TestcontainersConfiguration;
import com.plantswap.common.image.TestImages;
import io.minio.GetObjectArgs;
import io.minio.ListObjectsArgs;
import io.minio.MinioClient;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.MinIOContainer;

class ListingIntegrationTest extends ListingTestSupport {

    @Autowired
    private MinIOContainer minio;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void lifecycle_draftPublishArchive() {
        String token = verifiedUser();
        String id = createDraft(token, swapBody("Pothos cutting"));

        // DRAFT is private; publish without a photo is refused.
        assertThat(http.getForEntity("/api/v1/listings/" + id, Map.class).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(action(token, id, "publish").getBody()).containsEntry("code", "LISTING_PHOTO_REQUIRED");

        upload(token, id, TestImages.png(40, 30));
        var published = action(token, id, "publish");
        assertThat(published.getBody()).containsEntry("status", "ACTIVE").containsKey("publishedAt");
        assertThat(http.getForEntity("/api/v1/listings/" + id, Map.class).getBody()).containsEntry("status", "ACTIVE");

        // ACTIVE → ACTIVE again is not a transition.
        assertThat(action(token, id, "publish").getBody()).containsEntry("code", "LISTING_INVALID_TRANSITION");

        assertThat(action(token, id, "archive").getBody()).containsEntry("status", "ARCHIVED");
        assertThat(action(token, id, "publish").getBody()).containsEntry("code", "LISTING_INVALID_TRANSITION");
        assertThat(action(token, id, "archive").getBody()).containsEntry("code", "LISTING_INVALID_TRANSITION");

        // Archived is gone from public view and can't be edited.
        assertThat(http.getForEntity("/api/v1/listings/" + id, Map.class).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        var edit = exchange(HttpMethod.PATCH, "/api/v1/listings/" + id, Map.of("title", "New title"), bearer(token));
        assertThat(edit.getBody()).containsEntry("code", "LISTING_NOT_EDITABLE");
    }

    @Test
    void draftCanBeArchived() {
        String token = verifiedUser();
        String id = createDraft(token, swapBody("Spare draft"));
        assertThat(action(token, id, "archive").getBody()).containsEntry("status", "ARCHIVED");
    }

    @Test
    void unverifiedUsersCannotCreateListings() {
        String email = "u-" + UUID.randomUUID() + "@example.com";
        register(email);
        String token = accessToken(login(email, PASSWORD));
        var res = create(token, swapBody("Not yet"));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(res.getBody()).containsEntry("code", "AUTH_EMAIL_NOT_VERIFIED");
    }

    @Test
    void onlyTheOwnerCanChangeAListing() {
        String id = createActive(verifiedUser(), swapBody("Mine"));
        String stranger = verifiedUser();
        assertThat(action(stranger, id, "archive").getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        var edit = exchange(HttpMethod.PATCH, "/api/v1/listings/" + id, Map.of("title", "Hijacked"), bearer(stranger));
        assertThat(edit.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(upload(stranger, id, TestImages.png(10, 10)).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void validationAndConsistencyRules() {
        String token = verifiedUser();
        var noSpecies = swapBody("No species");
        noSpecies.remove("speciesText");
        assertThat(create(token, noSpecies).getBody()).containsEntry("code", "LISTING_SPECIES_REQUIRED");

        var noWant = swapBody("Swap without a want");
        noWant.put("openToOffers", false);
        assertThat(create(token, noWant).getBody()).containsEntry("code", "LISTING_WANT_REQUIRED");

        var shortTitle = swapBody("ab");
        assertThat(create(token, shortTitle).getBody()).containsEntry("code", "VALIDATION_FAILED");

        // GIVEAWAY drops swap-only fields.
        var giveaway = swapBody("Free aloe");
        giveaway.put("type", "GIVEAWAY");
        giveaway.put("lookingFor", "anything");
        var res = create(token, giveaway);
        assertThat(res.getBody()).containsEntry("type", "GIVEAWAY").containsEntry("openToOffers", false);
        assertThat(res.getBody().get("lookingFor")).isNull();
    }

    @Test
    @SuppressWarnings("unchecked")
    void patchUpdatesOnlyGivenFieldsAndDefaultsAreaToOwner() {
        String token = verifiedUser();
        var body = swapBody("Old title");
        body.put("speciesId", speciesId("Money"));
        body.put("wantedSpeciesIds", List.of(speciesId("Snake")));
        var created = create(token, body).getBody();
        assertThat(((Map<String, Object>) created.get("area")).get("id")).isEqualTo(anyAreaId().intValue());
        assertThat((List<?>) created.get("wantedSpecies")).hasSize(1);

        String id = (String) created.get("publicId");
        var updated = exchange(HttpMethod.PATCH, "/api/v1/listings/" + id,
                Map.of("title", "New title", "description", "", "speciesId", 0), bearer(token)).getBody();
        assertThat(updated).containsEntry("title", "New title").containsEntry("size", "MEDIUM");
        assertThat(updated.get("species")).isNull();
        assertThat(updated.get("description")).isNull();
    }

    @Test
    @SuppressWarnings("unchecked")
    void EC12_EC15_ownerSeesWarningsAndRepeatPricingIsAutoReported() {
        String token = verifiedUser();
        var body = swapBody("মানি প্ল্যান্ট ২০০ টাকা");
        body.put("description", "কল করুন ০১৭১২৩৪৫৬৭৮");
        String first = createDraft(token, body);
        var detail = exchange(HttpMethod.GET, "/api/v1/listings/" + first, null, bearer(token)).getBody();
        assertThat((List<Object>) detail.get("warnings")).containsExactlyInAnyOrder("PRICE_MENTIONED", "CONTACT_INFO");

        upload(token, first, TestImages.png(20, 20));
        action(token, first, "publish");
        assertThat(reportsFor(first)).isZero(); // first time: warning only

        // Strangers never see the author's warnings.
        assertThat((List<?>) http.getForEntity("/api/v1/listings/" + first, Map.class).getBody().get("warnings")).isEmpty();

        String second = createActive(token, swapBody("Snake plant, price 300tk"));
        assertThat(reportsFor(second)).isEqualTo(1);
    }

    @Test
    void imagesAreCappedAtSixAndCanBeReorderedAndDeleted() throws Exception {
        String token = verifiedUser();
        String id = createDraft(token, swapBody("Six photos"));
        Map<?, ?> last = null;
        for (int i = 0; i < 6; i++) {
            var res = upload(token, id, TestImages.png(30 + i, 30));
            assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
            last = res.getBody();
        }
        int objectsBefore = objectCount(id);
        assertThat(objectsBefore).isEqualTo(12); // full + thumb each

        // EC20: a rejected 7th upload leaves nothing behind in storage.
        assertThat(upload(token, id, TestImages.png(10, 10)).getBody()).containsEntry("code", "LISTING_IMAGE_LIMIT");
        assertThat(objectCount(id)).isEqualTo(objectsBefore);

        List<Long> imageIds = images(last).stream().map(i -> ((Number) i.get("id")).longValue()).toList();
        List<Long> reversed = imageIds.reversed();
        var reordered = exchange(HttpMethod.PUT, "/api/v1/listings/" + id + "/images/order",
                Map.of("imageIds", reversed), bearer(token)).getBody();
        assertThat(images(reordered).stream().map(i -> ((Number) i.get("id")).longValue()).toList()).isEqualTo(reversed);

        var bad = exchange(HttpMethod.PUT, "/api/v1/listings/" + id + "/images/order",
                Map.of("imageIds", reversed.subList(0, 3)), bearer(token));
        assertThat(bad.getBody()).containsEntry("code", "VALIDATION_FAILED");

        var afterDelete = exchange(HttpMethod.DELETE, "/api/v1/listings/" + id + "/images/" + reversed.getFirst(), null, bearer(token)).getBody();
        assertThat(images(afterDelete)).hasSize(5).extracting(i -> i.get("position")).containsExactly(0, 1, 2, 3, 4);
        assertThat(objectCount(id)).isEqualTo(10);
    }

    @Test
    void activeListingKeepsAtLeastOnePhoto() {
        String token = verifiedUser();
        String id = createActive(token, swapBody("One photo"));
        var detail = exchange(HttpMethod.GET, "/api/v1/listings/" + id, null, bearer(token)).getBody();
        Object imageId = images(detail).getFirst().get("id");
        var res = exchange(HttpMethod.DELETE, "/api/v1/listings/" + id + "/images/" + imageId, null, bearer(token));
        assertThat(res.getBody()).containsEntry("code", "LISTING_PHOTO_REQUIRED");
    }

    @Test
    void EC17_EC18_photosAreReencodedWebpWithoutGpsPlusThumb() throws Exception {
        String token = verifiedUser();
        String id = createDraft(token, swapBody("GPS photo"));
        var res = upload(token, id, TestImages.jpegWithGpsAndOrientation(2400, 1200, 6));
        Map<String, Object> image = images(res.getBody()).getFirst();
        // Orientation 6 rotates 2400x1200 to portrait, then the long side is capped at 1600.
        assertThat(image).containsEntry("width", 800).containsEntry("height", 1600);

        for (String key : List.of("url", "thumbUrl")) {
            byte[] stored = readObject((String) image.get(key));
            assertThat(new String(stored, 8, 4, StandardCharsets.US_ASCII)).isEqualTo("WEBP");
            assertThat(ImageMetadataReader.readMetadata(new ByteArrayInputStream(stored))
                    .getFirstDirectoryOfType(GpsDirectory.class)).isNull();
        }

        var svg = upload(token, id, "<svg onload=alert(1)/>".getBytes(StandardCharsets.UTF_8));
        assertThat(svg.getBody()).containsEntry("code", "IMAGE_UNSUPPORTED_TYPE");
    }

    @Test
    void EC19_hugeDimensionsAreRejectedBeforeDecoding() {
        String token = verifiedUser();
        String id = createDraft(token, swapBody("Huge"));
        var res = upload(token, id, TestImages.png(9000, 10));
        assertThat(res.getBody()).containsEntry("code", "IMAGE_DIMENSIONS_TOO_LARGE");
    }

    @Test
    void EC21_heicGetsAClearCode() {
        String token = verifiedUser();
        String id = createDraft(token, swapBody("iPhone photo"));
        byte[] heic = new byte[64];
        System.arraycopy("....ftypheic".getBytes(StandardCharsets.US_ASCII), 0, heic, 0, 12);
        assertThat(upload(token, id, heic).getBody()).containsEntry("code", "IMAGE_HEIC_UNSUPPORTED");
    }

    @Test
    void myListingsShowEveryStatusButPublicProfileOnlyActive() {
        String token = verifiedUser();
        String draft = createDraft(token, swapBody("My draft"));
        String active = createActive(token, swapBody("My active"));
        var mine = exchange(HttpMethod.GET, "/api/v1/me/listings", null, bearer(token));
        assertThat(ids(mine)).containsExactlyInAnyOrder(draft, active);
        assertThat(mine.getBody()).containsEntry("total", 2).containsEntry("page", 0);

        var drafts = exchange(HttpMethod.GET, "/api/v1/me/listings?status=DRAFT", null, bearer(token));
        assertThat(ids(drafts)).containsExactly(draft);

        String owner = (String) ((Map<?, ?>) http.getForEntity("/api/v1/listings/" + active, Map.class)
                .getBody().get("owner")).get("publicId");
        var profile = http.getForEntity("/api/v1/users/" + owner + "/listings", Map.class);
        assertThat(ids(profile)).containsExactly(active);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> images(Map<?, ?> detail) {
        return (List<Map<String, Object>>) detail.get("images");
    }

    private Integer reportsFor(String listingPublicId) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM reports r JOIN listings l ON l.id = r.target_id
                WHERE r.target_type = 'LISTING' AND l.public_id = ?::uuid""", Integer.class, listingPublicId);
    }

    private MinioClient minioClient() {
        return MinioClient.builder().endpoint(minio.getS3URL())
                .credentials(minio.getUserName(), minio.getPassword()).build();
    }

    private int objectCount(String listingId) {
        var objects = minioClient().listObjects(ListObjectsArgs.builder()
                .bucket(TestcontainersConfiguration.BUCKET).prefix("listings/" + listingId + "/").recursive(true).build());
        return (int) StreamSupport.stream(objects.spliterator(), false).count();
    }

    private byte[] readObject(String publicUrl) throws Exception {
        String marker = TestcontainersConfiguration.BUCKET + "/";
        String key = publicUrl.substring(publicUrl.indexOf(marker) + marker.length());
        try (var in = minioClient().getObject(GetObjectArgs.builder()
                .bucket(TestcontainersConfiguration.BUCKET).object(key).build())) {
            return in.readAllBytes();
        }
    }
}
