package com.analytical.ehr.service;

import com.analytical.ehr.dto.ScatterExposureRangeRow;
import com.analytical.ehr.dto.ScatterPoint;
import com.analytical.ehr.dto.ScatterPointRow;
import com.analytical.ehr.repository.FactAmrRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Service for scatter plot data based on prior antibiotic exposure and susceptibility.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ScatterPlotService {

    private static final int BUCKET_COUNT = 5;
    private static final int MIN_BUCKET_SIZE = 1;
    private static final String CACHE_NAME = "ehrScatterAll";
    private static final String CACHE_KEY = "all";

    private final FactAmrRepository factAmrRepository;
    private final CacheManager cacheManager;

    @Transactional(readOnly = true)
    public List<ScatterPoint> getScatterByFilters(List<String> organisms, List<String> antibiotics) {
        if (hasSelectionFilters(organisms, antibiotics)) {
            return getScatterFiltered(organisms, antibiotics);
        }
        return getScatterCached();
    }

    private List<ScatterPoint> getScatterCached() {
        Cache cache = cacheManager.getCache(CACHE_NAME);
        if (cache != null) {
            List<ScatterPoint> cached = cache.get(CACHE_KEY, List.class);
            if (cached != null && !cached.isEmpty()) {
                return cached;
            }
        }

        log.info("Generating and caching no-filter scatter plot data");
        BucketSizes bucketSizes = resolveBucketSizes(factAmrRepository.findScatterExposureRangesCached());
        List<ScatterPoint> computed = factAmrRepository.findScatterPointsCached(
                bucketSizes.antibioticBucketSize(),
                bucketSizes.organismBucketSize())
            .stream()
            .filter(Objects::nonNull)
            .map(this::mapScatterPoint)
            .collect(Collectors.toList());

        if (cache != null && !computed.isEmpty()) {
            cache.put(CACHE_KEY, computed);
        }
        return computed;
    }

    private List<ScatterPoint> getScatterFiltered(List<String> organisms, List<String> antibiotics) {
        log.info("Fetching scatter plot points with filters organisms={} antibiotics={}", organisms, antibiotics);
        BucketSizes bucketSizes = resolveBucketSizes(
                factAmrRepository.findScatterExposureRangesFiltered(
                        listToArray(organisms),
                        listToArray(antibiotics)));
        return factAmrRepository.findScatterPointsFiltered(
                listToArray(organisms),
                listToArray(antibiotics),
                bucketSizes.antibioticBucketSize(),
                bucketSizes.organismBucketSize())
            .stream()
            .filter(Objects::nonNull)
            .map(this::mapScatterPoint)
            .collect(Collectors.toList());
    }

    private BucketSizes resolveBucketSizes(List<ScatterExposureRangeRow> ranges) {
        int antibioticBucket = resolveBucketSizeForGroup(ranges, "antibiotic");
        int organismBucket = resolveBucketSizeForGroup(ranges, "organism");
        return new BucketSizes(antibioticBucket, organismBucket);
    }

    private int resolveBucketSizeForGroup(List<ScatterExposureRangeRow> ranges, String exposureGroup) {
        if (ranges == null || ranges.isEmpty()) {
            return MIN_BUCKET_SIZE;
        }

        return ranges.stream()
                .filter(range -> exposureGroup.equalsIgnoreCase(range.getExposureGroup()))
                .findFirst()
                .map(range -> calculateBucketSize(range.getMinDay(), range.getMaxDay()))
                .orElse(MIN_BUCKET_SIZE);
    }

    private int calculateBucketSize(Integer minDay, Integer maxDay) {
        if (minDay == null || maxDay == null) {
            return MIN_BUCKET_SIZE;
        }

        int span = Math.max(MIN_BUCKET_SIZE, maxDay - minDay + 1);
        return Math.max(MIN_BUCKET_SIZE, (int) Math.ceil(span / (double) BUCKET_COUNT));
    }

    private record BucketSizes(int antibioticBucketSize, int organismBucketSize) {
    }

    private ScatterPoint mapScatterPoint(ScatterPointRow row) {
        Integer totalCount = row.getTotalCount() == null ? null : row.getTotalCount().intValue();
        Integer resistantCount = row.getResistantCount() == null ? null : row.getResistantCount().intValue();
        return ScatterPoint.builder()
            .x(row.getX())
            .y(row.getY())
            .totalCount(totalCount)
            .resistantCount(resistantCount)
            .exposureType(row.getExposureType())
            .exposureGroup(row.getExposureGroup())
            .build();
    }

    private boolean hasSelectionFilters(List<String> organisms, List<String> antibiotics) {
        return (organisms != null && !organisms.isEmpty())
                || (antibiotics != null && !antibiotics.isEmpty());
    }

    private String[] listToArray(List<String> values) {
        if (values == null || values.isEmpty()) {
            return new String[0];
        }
        return values.toArray(new String[0]);
    }
}
