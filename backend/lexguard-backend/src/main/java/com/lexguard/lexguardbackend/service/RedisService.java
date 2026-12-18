package com.lexguard.lexguardbackend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

@Service
public class RedisService {

    private static final Logger log = LoggerFactory.getLogger(RedisService.class);
    private final StringRedisTemplate redisTemplate;

    public RedisService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public void setValue(String key, String value, Duration ttl) {
        try {
            redisTemplate.opsForValue().set(key, value, ttl);
        } catch (Exception e) {
            log.warn("Redis unavailable during SET for key {}: {}", key, e.getMessage());
        }
    }

    public String getValue(String key) {
        try {
            return redisTemplate.opsForValue().get(key);
        } catch (Exception e) {
            log.warn("Redis unavailable during GET for key {}: {}", key, e.getMessage());
            return null;
        }
    }

    public List<String> getValues(List<String> keys) {
        if (keys == null || keys.isEmpty()) {
            return Collections.emptyList();
        }
        try {
            List<String> values = redisTemplate.opsForValue().multiGet(keys);
            if (values == null) {
                return new ArrayList<>(Collections.nCopies(keys.size(), null));
            }
            return values;
        } catch (Exception e) {
            log.warn("Redis unavailable during MGET for {} keys: {}", keys.size(), e.getMessage());
            return new ArrayList<>(Collections.nCopies(keys.size(), null));
        }
    }

    public boolean hasKey(String key) {
        try {
            return Boolean.TRUE.equals(redisTemplate.hasKey(key));
        } catch (Exception e) {
            log.warn("Redis unavailable during EXISTS for key {}: {}", key, e.getMessage());
            return false;
        }
    }

    public Boolean deleteValue(String key) {
        try {
            return redisTemplate.delete(key);
        } catch (Exception e) {
            log.warn("Redis unavailable during DELETE for key {}: {}", key, e.getMessage());
            return false;
        }
    }

    public long deleteValues(Collection<String> keys) {
        if (keys == null || keys.isEmpty()) {
            return 0L;
        }
        try {
            Long deleted = redisTemplate.delete(keys);
            return deleted != null ? deleted : 0L;
        } catch (Exception e) {
            log.warn("Redis unavailable during batch DELETE for {} keys: {}", keys.size(), e.getMessage());
            return 0L;
        }
    }
}