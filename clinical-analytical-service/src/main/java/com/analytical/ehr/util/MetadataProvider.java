package com.analytical.ehr.util;

import com.analytical.ehr.dto.DropdownResponse;

import java.util.List;

/**
 * Functional interface for EHR metadata providers.
 */
@FunctionalInterface
public interface MetadataProvider {
    List<DropdownResponse<String, String>> getMetadata();
}
