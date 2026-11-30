package com.analytical.ehr.dto;

/**
 * Projection for exposure-day ranges used to build dynamic scatter buckets.
 */
public interface ScatterExposureRangeRow {
    String getExposureGroup();

    Integer getMinDay();

    Integer getMaxDay();
}
