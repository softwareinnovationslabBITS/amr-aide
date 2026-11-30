package com.analytical.amr.util;

/**
 * Callback invoked when parsing of a single CSV row fails.
 */
@FunctionalInterface
public interface CsvRowFailureConsumer {
    void accept(int rowNumber, String[] row, Exception exception);
}
