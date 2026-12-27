package com.plantswap.user;

import static org.assertj.core.api.Assertions.assertThat;

import com.drew.imaging.ImageMetadataReader;
import com.drew.metadata.exif.GpsDirectory;
import com.plantswap.AbstractIntegrationTest;
import com.plantswap.common.image.TestImages;
import java.io.ByteArrayInputStream;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;

class ProfileIntegrationTest extends AbstractIntegrationTest {

    private String token() {
        return accessToken(registerAndVerify("p-" + UUID.randomUUID() + "@example.com"));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> patch(String token, Map<String, ?> body) {
        var res = exchange(HttpMethod.PATCH, "/api/v1/me", body, bearer(token));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        return res.getBody();
    }

    @Test
    @SuppressWarnings("unchecked")
    void updateProfileFieldsAndClearOptionalOnes() {
        String token = token();
        Map<String, Object> me = patch(token, Map.of("displayName", "  রহিম  ", "bio", "গাছ ভালোবাসি", "areaId", 2, "locale", "bn"));
        assertThat(me).containsEntry("displayName", "রহিম").containsEntry("bio", "গাছ ভালোবাসি").containsEntry("locale", "bn");
        assertThat((Map<String, Object>) me.get("area")).containsEntry("id", 2).containsKeys("nameBn", "nameEn");

        Map<String, Object> cleared = patch(token, Map.of("bio", ""));
        assertThat(cleared.get("bio")).isNull();
        assertThat(cleared).containsEntry("displayName", "রহিম"); // untouched fields stay

        var badArea = exchange(HttpMethod.PATCH, "/api/v1/me", Map.of("areaId", 999_999), bearer(token));
        assertThat(badArea.getBody()).containsEntry("code", "AREA_INVALID");
    }

    @Test
    void EC28_phoneWithBanglaDigitsIsNormalised() {
        String token = token();
        assertThat(patch(token, Map.of("phone", "০১৭১২-৩৪৫৬৭৮"))).containsEntry("phone", "01712345678");

        var invalid = exchange(HttpMethod.PATCH, "/api/v1/me", Map.of("phone", "১২৩"), bearer(token));
        assertThat(invalid.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(invalid.getBody()).containsEntry("code", "VALIDATION_FAILED");

        assertThat(patch(token, Map.of("phone", "")).get("phone")).isNull();
    }

    @Test
    void publicProfileNeverExposesEmailOrPhone() {
        String token = token();
        Map<String, Object> me = patch(token, Map.of("phone", "01712345678"));
        var res = http.getForEntity("/api/v1/users/" + me.get("publicId"), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody()).containsKeys("displayName", "area", "memberSince", "stats")
                .doesNotContainKeys("email", "phone");

        assertThat(http.getForEntity("/api/v1/users/" + UUID.randomUUID(), Map.class).getBody())
                .containsEntry("code", "NOT_FOUND");
    }

    @Test
    void EC18_avatarIsStoredAsWebpWithoutGps() throws Exception {
        String token = token();
        var res = uploadAvatar(token, TestImages.jpegWithGpsAndOrientation(900, 600, 6), "me.jpg");
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        String url = (String) res.getBody().get("avatarUrl");
        assertThat(url).endsWith(".webp");

        // The bucket isn't public in tests, so read the object back through the S3 API instead of HTTP.
        byte[] stored = readObject(url);
        assertThat(new String(stored, 8, 4)).isEqualTo("WEBP");
        assertThat(ImageMetadataReader.readMetadata(new ByteArrayInputStream(stored))
                .getFirstDirectoryOfType(GpsDirectory.class)).isNull();
    }

    @Test
    void EC17_avatarRejectsNonImagesWhateverTheirName() {
        var res = uploadAvatar(token(), "<svg onload=alert(1)/>".getBytes(), "cute.jpg");
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
        assertThat(res.getBody()).containsEntry("code", "IMAGE_UNSUPPORTED_TYPE");
    }

    private org.springframework.http.ResponseEntity<Map> uploadAvatar(String token, byte[] bytes, String filename) {
        var body = new LinkedMultiValueMap<String, Object>();
        body.add("file", new ByteArrayResource(bytes) {
            @Override
            public String getFilename() {
                return filename;
            }
        });
        HttpHeaders headers = bearer(token);
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        return http.exchange("/api/v1/me/avatar", HttpMethod.POST, new org.springframework.http.HttpEntity<>(body, headers), Map.class);
    }

    @org.springframework.beans.factory.annotation.Autowired
    private org.testcontainers.containers.MinIOContainer minio;

    private byte[] readObject(String publicUrl) throws Exception {
        String key = publicUrl.substring(publicUrl.indexOf(com.plantswap.TestcontainersConfiguration.BUCKET + "/")
                + com.plantswap.TestcontainersConfiguration.BUCKET.length() + 1);
        var client = io.minio.MinioClient.builder().endpoint(minio.getS3URL())
                .credentials(minio.getUserName(), minio.getPassword()).build();
        try (var in = client.getObject(io.minio.GetObjectArgs.builder()
                .bucket(com.plantswap.TestcontainersConfiguration.BUCKET).object(key).build())) {
            return in.readAllBytes();
        }
    }
}
