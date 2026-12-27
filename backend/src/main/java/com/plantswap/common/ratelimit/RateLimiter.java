package com.plantswap.common.ratelimit;

import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Fixed-window counter in Redis (EC16). Throws {@link RateLimitedException} → 429 + Retry-After.
 * ponytail: fixed window allows up to 2x burst at a window edge; switch to bucket4j if that matters.
 */
@Component
public class RateLimiter {

    private final StringRedisTemplate redis;

    public RateLimiter(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public void check(String key, int limit, Duration window) {
        String k = "rl:" + key;
        // SET NX EX first so the key always carries a TTL, even if INCR were the first write.
        redis.opsForValue().setIfAbsent(k, "0", window);
        Long count = redis.opsForValue().increment(k);
        if (count != null && count > limit) {
            Long ttl = redis.getExpire(k, TimeUnit.SECONDS);
            throw new RateLimitedException(ttl != null && ttl > 0 ? ttl : window.toSeconds());
        }
    }
}
