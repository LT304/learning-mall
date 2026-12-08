package com.example.mall;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

@Component
public class ProductDetailCache {

    private static final Logger log = LoggerFactory.getLogger(ProductDetailCache.class);
    private static final String KEY_PREFIX = "learning-mall:product:detail:";
    private static final int BASE_TTL_SECONDS = 30;
    private static final Duration MISSING_TTL = Duration.ofSeconds(10);
    private static final String MISSING_VALUE = "MISSING";

    // hit 为 true、product 为 null 时，表示 Redis 记住了商品不存在。
    record Lookup(boolean hit, Product product) {
    }

    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final DefaultRedisScript<Long> writeIfOwnerScript = new DefaultRedisScript<>();

    public ProductDetailCache(StringRedisTemplate redis, ObjectMapper json) {
        this.redis = redis;
        this.json = json;
        writeIfOwnerScript.setLocation(new ClassPathResource("write-product-cache-if-owner.lua"));
        writeIfOwnerScript.setResultType(Long.class);
    }

    Lookup get(long id) {
        try {
            String value = redis.opsForValue().get(KEY_PREFIX + id);
            if (value == null) {
                log.info("商品 {} 缓存未命中", id);
                return new Lookup(false, null);
            }
            if (MISSING_VALUE.equals(value)) {
                log.info("商品 {} 命中空结果缓存", id);
                return new Lookup(true, null);
            }
            var payload = json.readTree(value);
            // 旧缓存缺少商品照片信息时，重新查询 MySQL。
            if (!payload.has("price") || !payload.has("hasImage")) {
                return new Lookup(false, null);
            }
            CachedProduct cached = json.treeToValue(payload, CachedProduct.class);
            if (cached == null || cached.id() != id || cached.name() == null) {
                return new Lookup(false, null);
            }
            log.info("商品 {} 缓存命中", id);
            return new Lookup(true, new Product(cached.id(), cached.name(), cached.stock(), cached.price(), cached.hasImage()));
        } catch (DataAccessException | JacksonException error) {
            log.warn("商品 {} 缓存读取失败，本次查 MySQL：{}", id, error.getClass().getSimpleName());
            return new Lookup(false, null);
        }
    }

    public void put(Product product) {
        long id = product.getId();
        try {
            String value = toJson(product);
            Duration ttl = productTtl();
            redis.opsForValue().set(KEY_PREFIX + id, value, ttl);
            log.info("商品 {} 已写入缓存，保留 {} 秒", id, ttl.toSeconds());
        } catch (DataAccessException | JacksonException error) {
            log.warn("商品 {} 缓存写入失败：{}", id, error.getClass().getSimpleName());
        }
    }

    // product 为 null 时，保存短期的 MISSING 标记。
    void putIfOwner(long id, Product product, String token) {
        try {
            boolean missing = product == null;
            String value = missing ? MISSING_VALUE : toJson(product);
            Duration ttl = missing ? MISSING_TTL : productTtl();
            Long written = redis.execute(writeIfOwnerScript,
                    List.of(RedisProductLock.keyFor(id), KEY_PREFIX + id),
                    token, value, Long.toString(ttl.toSeconds()), missing ? "NX" : "");
            if (Long.valueOf(1).equals(written)) {
                log.info("商品 {} 已通过持锁检查回填缓存，保留 {} 秒", id, ttl.toSeconds());
            } else {
                log.info("商品 {} 跳过缓存回填，锁已失效或空结果无需覆盖现有缓存", id);
            }
        } catch (DataAccessException | JacksonException error) {
            log.warn("商品 {} 的持锁回填写入失败：{}", id, error.getClass().getSimpleName());
        }
    }

    private String toJson(Product product) {
        return json.writeValueAsString(new CachedProduct(product.getId(), product.getName(), product.getStock(), product.getPrice(), product.getImageUrl() != null));
    }

    private Duration productTtl() {
        // TODO（错开缓存过期时间）：每次调用随机取 0 到 10 秒，包含 0 和 10。
        // 把随机秒数加到 BASE_TTL_SECONDS，再用 Duration.ofSeconds 返回结果。
        // ThreadLocalRandom.current().nextInt(下限, 上限) 包含下限，上限不包含。
          int  extraSeconds=ThreadLocalRandom.current().nextInt(0,11);
        return Duration.ofSeconds(BASE_TTL_SECONDS+extraSeconds);
    }

    void putMissing(long id) {
        try {
            // 对应 SET 键 MISSING NX EX 10。NX 只在键不存在时写入。
            if (Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(KEY_PREFIX + id, MISSING_VALUE, MISSING_TTL))) {
                log.info("商品 {} 的空结果已缓存，保留 10 秒", id);
            }
        } catch (DataAccessException error) {
            log.warn("商品 {} 的空结果缓存写入失败：{}", id, error.getClass().getSimpleName());
        }
    }

    public void evict(long id) {
        try {
            // 对应 Redis 的 DEL。这里只删指定商品的详情键。
            if (Boolean.TRUE.equals(redis.delete(KEY_PREFIX + id))) {
                log.info("商品 {} 的详情缓存已删除", id);
            }
        } catch (DataAccessException error) {
            log.warn("商品 {} 的详情缓存删除失败，等待缓存过期：{}", id, error.getClass().getSimpleName());
        }
    }

    private record CachedProduct(long id, String name, int stock, BigDecimal price, boolean hasImage) {
    }
}
