package com.plantswap;

import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MinIOContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    public static final String BUCKET = "plantswap-test";

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer("postgres:16-alpine");
    }

    @Bean
    @ServiceConnection(name = "redis")
    GenericContainer<?> redis() {
        return new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);
    }

    /** Same community image as compose (upstream stopped publishing minio/minio). */
    @Bean
    MinIOContainer minio() throws Exception {
        MinIOContainer minio = new MinIOContainer(DockerImageName.parse("pgsty/minio").asCompatibleSubstituteFor("minio/minio"));
        minio.start();
        MinioClient.builder().endpoint(minio.getS3URL()).credentials(minio.getUserName(), minio.getPassword()).build()
                .makeBucket(MakeBucketArgs.builder().bucket(BUCKET).build());
        return minio;
    }

    @Bean
    DynamicPropertyRegistrar storageProperties(MinIOContainer minio) {
        return registry -> {
            registry.add("app.storage.endpoint", minio::getS3URL);
            registry.add("app.storage.access-key", minio::getUserName);
            registry.add("app.storage.secret-key", minio::getPassword);
            registry.add("app.storage.bucket", () -> BUCKET);
            registry.add("app.storage.public-url", () -> minio.getS3URL() + "/" + BUCKET);
            registry.add("app.storage.presign-endpoint", minio::getS3URL);
        };
    }
}
