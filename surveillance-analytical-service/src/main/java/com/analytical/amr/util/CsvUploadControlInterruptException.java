package com.analytical.amr.util;

/**
 * Signals an external upload control action (pause or cancel) during parsing.
 */
public class CsvUploadControlInterruptException extends RuntimeException {
    private final String action;

    public CsvUploadControlInterruptException(String action) {
        super(AmrIngestionConstants.Parsing.UPLOAD_CONTROL_INTERRUPT_PREFIX + action);
        this.action = action;
    }

    public String getAction() {
        return action;
    }
}
