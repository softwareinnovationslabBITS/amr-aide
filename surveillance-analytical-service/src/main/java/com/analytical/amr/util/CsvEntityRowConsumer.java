package com.analytical.amr.util;

/**
 * Consumer callback for parsed AMR entity rows.
 */
@FunctionalInterface
public interface CsvEntityRowConsumer {
    void accept(CsvEntityRow entityRow) throws Exception;
}
