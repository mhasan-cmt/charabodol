package com.plantswap.deal.service;

import com.plantswap.common.ApiException;
import java.time.Duration;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * {@code Idempotency-Key} for POST /deals (EC03), kept in Redis for 24h instead of the
 * {@code idempotency_keys} table: the value is only ever "in progress" or the created deal's id.
 */
@Component
public class IdempotencyKeys {

    static final Duration TTL = Duration.ofHours(24);
    private static final String PENDING = "pending";
    private static final int MAX_KEY_LENGTH = 100;

    private final StringRedisTemplate redis;

    public IdempotencyKeys(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** Null to proceed (key claimed or absent); the earlier deal's id to replay; 409 while the first is in flight. */
    public UUID begin(UUID userId, String key) {
        if (key == null || key.isBlank()) return null;
        if (key.length() > MAX_KEY_LENGTH) throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        String redisKey = redisKey(userId, key);
        if (Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(redisKey, PENDING, TTL))) {
            // If the creating transaction fails, free the key so the client can retry with it.
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) redis.delete(redisKey);
                }
            });
            return null;
        }
        String existing = redis.opsForValue().get(redisKey);
        if (existing == null || PENDING.equals(existing)) throw new ApiException(HttpStatus.CONFLICT, "CONFLICT");
        return UUID.fromString(existing);
    }

    /** Records the result once the creating transaction has committed. */
    public void complete(UUID userId, String key, UUID dealId) {
        if (key == null || key.isBlank()) return;
        String redisKey = redisKey(userId, key);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                redis.opsForValue().set(redisKey, dealId.toString(), TTL);
            }
        });
    }

    private static String redisKey(UUID userId, String key) {
        return "idem:deal:" + userId + ":" + key;
    }
}
