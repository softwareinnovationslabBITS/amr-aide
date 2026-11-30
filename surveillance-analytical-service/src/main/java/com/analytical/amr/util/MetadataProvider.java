package com.analytical.amr.util;

import com.analytical.amr.dto.DropdownResponse;

import java.util.List;

/**
 * Functional interface for providing metadata as dropdown options.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
@FunctionalInterface
public interface MetadataProvider {
    /** Returns the list of dropdown options for this metadata type. */
    List<DropdownResponse<String, String>> getMetadata();
}
