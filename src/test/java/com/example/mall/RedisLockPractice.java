package com.example.mall;

import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

public class RedisLockPractice {

    private static final Duration LOCK_TTL = Duration.ofSeconds(15);

    private final StringRedisTemplate redis;
    private final DefaultRedisScript<Long> releaseScript;

    private RedisLockPractice(StringRedisTemplate redis, DefaultRedisScript<Long> releaseScript) {
        this.redis = redis;
        this.releaseScript = releaseScript;
    }

    public static void main(String[] args) throws Exception {
        String lua = Files.readString(Path.of("redis", "03-lock-release.lua"));
        var releaseScript = new DefaultRedisScript<>(lua, Long.class);

        var connectionFactory = new LettuceConnectionFactory("127.0.0.1", 6379);
        connectionFactory.afterPropertiesSet();
        try {
            var redis = new StringRedisTemplate(connectionFactory);
            var practice = new RedisLockPractice(redis, releaseScript);
            String key = "learning:redis:lock:java:" + UUID.randomUUID();
            String tokenA = UUID.randomUUID().toString();
            String tokenB = UUID.randomUUID().toString();

            System.out.println("A 抢锁：" + practice.tryAcquire(key, tokenA));
            System.out.println("B 抢锁：" + practice.tryAcquire(key, tokenB));
            System.out.println("B 尝试解锁：" + practice.release(key, tokenB));
            System.out.println("A 释放锁：" + practice.release(key, tokenA));
            System.out.println("B 再抢锁：" + practice.tryAcquire(key, tokenB));
            System.out.println("B 释放锁：" + practice.release(key, tokenB));
        } finally {
            connectionFactory.destroy();
        }
    }

    private boolean tryAcquire(String key, String token) {
        // TODO 1（抢锁）：用 redis.opsForValue().setIfAbsent 写入 key、token 和 LOCK_TTL。
        // 用 Boolean.TRUE.equals(...) 判断是否写入成功，再返回布尔值。
        Boolean acquired=redis.opsForValue().setIfAbsent(key,token,LOCK_TTL);

        return Boolean.TRUE.equals(acquired);
    }

    private Long release(String key, String token) {
        // TODO 2（释放锁）：用 redis.execute 执行 releaseScript 并返回结果。
        // 参数顺序为脚本、键列表、持有者标记。用 List.of(key) 构造键列表。
        return redis.execute(releaseScript,List.of(key),token) ;
    }
}
