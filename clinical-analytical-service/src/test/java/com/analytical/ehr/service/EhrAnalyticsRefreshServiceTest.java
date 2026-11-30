package com.analytical.ehr.service;

import org.junit.jupiter.api.Test;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class EhrAnalyticsRefreshServiceTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final CacheManager manager = mock(CacheManager.class);
    private final Cache cache = mock(Cache.class);
    private final EhrAnalyticsRefreshService service = new EhrAnalyticsRefreshService(jdbc, manager, mock(RedisTemplate.class));

    @Test
    void startupClearsCachedAggregatesAfterSchemaInitialization() {
        when(manager.getCache(anyString())).thenReturn(cache);
        service.onApplicationReady();
        verify(cache, times(13)).clear();
        verifyNoInteractions(jdbc);
    }

    @Test
    void refreshingViewsAlsoInvalidatesCachedResults() {
        when(manager.getCache(anyString())).thenReturn(cache);
        service.refreshViewsAndCaches("test");
        verify(jdbc).execute("REFRESH MATERIALIZED VIEW mv_ehr_mdr_summary");
        verify(cache, times(13)).clear();
    }
}
