package com.plantswap.common.storage;

import com.plantswap.common.config.AppProperties;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MinioClient;
import io.minio.http.Method;
import java.time.Duration;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import java.io.ByteArrayInputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** S3-compatible object storage (MinIO). Keys are public under prefixes the bucket policy exposes. */
@Component
public class StorageService {

    private static final Logger log = LoggerFactory.getLogger(StorageService.class);

    /** Fixed region: presigning then needs no network round-trip to discover it. */
    private static final String REGION = "us-east-1";

    private final MinioClient client;
    private final MinioClient signer;
    private final AppProperties.Storage props;

    public StorageService(AppProperties app) {
        this.props = app.storage();
        this.client = MinioClient.builder()
                .endpoint(props.endpoint())
                .credentials(props.accessKey(), props.secretKey())
                .region(REGION)
                .build();
        String presignHost = props.presignEndpoint() == null ? props.endpoint() : props.presignEndpoint();
        this.signer = MinioClient.builder()
                .endpoint(presignHost)
                .credentials(props.accessKey(), props.secretKey())
                .region(REGION)
                .build();
    }

    /** Time-limited URL for an object outside the public prefixes (chat images). Signed offline. */
    public String presignedUrl(String key, Duration validFor) {
        if (key == null) return null;
        try {
            return signer.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    .method(Method.GET).bucket(props.bucket()).object(key)
                    .expiry((int) validFor.toSeconds()).build());
        } catch (Exception e) {
            throw new IllegalStateException("Could not sign URL for " + key, e);
        }
    }

    public void put(String key, byte[] bytes, String contentType) {
        try {
            client.putObject(PutObjectArgs.builder()
                    .bucket(props.bucket())
                    .object(key)
                    .stream(new ByteArrayInputStream(bytes), bytes.length, -1)
                    .contentType(contentType)
                    .build());
        } catch (Exception e) {
            throw new IllegalStateException("Storage put failed for " + key, e);
        }
    }

    /** Best effort: a leftover object is harmless, a failed request because of it is not. */
    public void deleteQuietly(String key) {
        if (key == null) return;
        try {
            client.removeObject(RemoveObjectArgs.builder().bucket(props.bucket()).object(key).build());
        } catch (Exception e) {
            log.warn("Could not delete object {}", key, e);
        }
    }

    public String publicUrl(String key) {
        return key == null ? null : props.publicUrl() + "/" + key;
    }
}
