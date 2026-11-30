package com.gateway.api.security;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
public class TokenBlacklistService {

    private static final String BLACKLIST_PREFIX = "auth:blacklist:token:";

    @Autowired
    private ReactiveStringRedisTemplate redisTemplate;

    public Mono<Boolean> isBlacklisted(String token) {
        return redisTemplate.hasKey(BLACKLIST_PREFIX + token).defaultIfEmpty(false);
    }
}
