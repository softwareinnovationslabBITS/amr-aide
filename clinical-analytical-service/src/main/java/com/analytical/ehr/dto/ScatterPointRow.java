package com.analytical.ehr.dto;

/**
 * Projection for scatter plot aggregation points.
 */
public interface ScatterPointRow {
    Integer getX();

    Double getY();

    Number getTotalCount();

    Number getResistantCount();

    String getExposureType();

    String getExposureGroup();
}
