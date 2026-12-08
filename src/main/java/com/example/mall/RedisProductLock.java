package com.example.mall;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

@Component
public class RedisProductLock {

    private static final Logger log = LoggerFactory.getLogger(RedisProductLock.class);
    private static final String KEY_PREFIX = "learning-mall:product:rebuild-lock:";
    private static final Duration LOCK_TTL = Duration.ofSeconds(15);

    private final StringRedisTemplate redis;
    private final DefaultRedisScript<Long> releaseScript = new DefaultRedisScript<>();

    public RedisProductLock(StringRedisTemplate redis) {
        this.redis = redis;
        releaseScript.setLocation(new ClassPathResource("release-product-lock.lua"));
        releaseScript.setResultType(Long.class);
    }

    static String keyFor(long productId) {
        return KEY_PREFIX + productId;
    }

    public boolean tryAcquire(long productId, String token) {
        return Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(keyFor(productId), token, LOCK_TTL));
    }

    public void release(long productId, String token) {
        try {
            redis.execute(releaseScript, List.of(keyFor(productId)), token);
        } catch (DataAccessException error) {
            log.warn("商品 {} 的重建锁释放失败，等待锁过期：{}", productId, error.getClass().getSimpleName());
        }
    }
}
