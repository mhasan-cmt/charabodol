package com.plantswap.listing;

import static org.assertj.core.api.Assertions.assertThat;

import com.plantswap.AbstractIntegrationTest;
import com.plantswap.common.image.TestImages;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.LinkedMultiValueMap;

/** Listing API helpers shared by the listing integration tests. */
public abstract class ListingTestSupport extends AbstractIntegrationTest {

    protected String verifiedUser() {
        return accessToken(registerAndVerify("l-" + UUID.randomUUID() + "@example.com"));
    }

    protected static Map<String, Object> swapBody(String title) {
        Map<String, Object> body = new HashMap<>();
        body.put("type", "SWAP");
        body.put("title", title);
        body.put("speciesText", "Unknown fern");
        body.put("size", "MEDIUM");
        body.put("careLevel", "EASY");
        body.put("light", "BRIGHT_INDIRECT");
        body.put("openToOffers", true);
        return body;
    }

    protected ResponseEntity<Map> create(String token, Map<String, Object> body) {
        return exchange(HttpMethod.POST, "/api/v1/listings", body, bearer(token));
    }

    protected String createDraft(String token, Map<String, Object> body) {
        var res = create(token, body);
        assertThat(res.getStatusCode()).as("create: %s", res.getBody()).isEqualTo(HttpStatus.CREATED);
        return (String) res.getBody().get("publicId");
    }

    /** Draft + one photo + publish. */
    protected String createActive(String token, Map<String, Object> body) {
        String id = createDraft(token, body);
        assertThat(upload(token, id, TestImages.png(40, 30)).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(action(token, id, "publish").getStatusCode()).isEqualTo(HttpStatus.OK);
        return id;
    }

    protected ResponseEntity<Map> action(String token, String id, String action) {
        return exchange(HttpMethod.POST, "/api/v1/listings/" + id + "/" + action, null, bearer(token));
    }

    protected ResponseEntity<Map> upload(String token, String id, byte[] bytes) {
        var body = new LinkedMultiValueMap<String, Object>();
        body.add("file", new ByteArrayResource(bytes) {
            @Override
            public String getFilename() {
                return "photo.jpg";
            }
        });
        HttpHeaders headers = bearer(token);
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        return http.exchange("/api/v1/listings/" + id + "/images", HttpMethod.POST, new HttpEntity<>(body, headers), Map.class);
    }

    @SuppressWarnings("unchecked")
    protected static List<Map<String, Object>> items(ResponseEntity<Map> page) {
        return (List<Map<String, Object>>) page.getBody().get("items");
    }

    protected static List<Object> ids(ResponseEntity<Map> page) {
        return items(page).stream().map(i -> i.get("publicId")).toList();
    }

    @SuppressWarnings("unchecked")
    protected Long speciesId(String query) {
        List<Map<String, Object>> found = http.getForObject("/api/v1/species?q=" + query, List.class);
        return ((Number) found.getFirst().get("id")).longValue();
    }
}
