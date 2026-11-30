package com.analytical.wgs.controller;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WgsControllerTest {

    @Mock
    private RedisTemplate<String, Object> redisTemplate;

    @InjectMocks
    private WgsController controller;

    @Test
    void healthReturnsServiceStatus() {
        ResponseEntity<Map<String, String>> response = controller.health();

        assertEquals(200, response.getStatusCode().value());
        assertEquals("WGS Analytical Service is running", response.getBody().get("status"));
    }

    @Test
    void clearCacheReturnsSuccessWhenRedisDeleteWorks() {
        ReflectionTestUtils.setField(controller, "redisTemplate", redisTemplate);
        when(redisTemplate.keys("wgs::*")).thenReturn(Set.of("wgs::1", "wgs::2"));
        when(redisTemplate.delete(Set.of("wgs::1", "wgs::2"))).thenReturn(2L);

        ResponseEntity<Map<String, String>> response = controller.clearCache();

        assertEquals(200, response.getStatusCode().value());
        assertEquals("success", response.getBody().get("status"));
    }

    @Test
    void clearCacheReturnsServerErrorOnException() {
        ReflectionTestUtils.setField(controller, "redisTemplate", redisTemplate);
        when(redisTemplate.keys("wgs::*")).thenThrow(new RuntimeException("boom"));

        ResponseEntity<Map<String, String>> response = controller.clearCache();

        assertEquals(500, response.getStatusCode().value());
        assertEquals("error", response.getBody().get("status"));
    }
}
