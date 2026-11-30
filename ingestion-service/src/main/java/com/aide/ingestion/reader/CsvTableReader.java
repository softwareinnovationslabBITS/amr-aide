package com.aide.ingestion.reader;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.FileReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Consumer;

@Component
@Slf4j
public class CsvTableReader {

    public List<String> readHeaders(File file) throws Exception {
        return readHeaders(file, null);
    }

    public List<String> readHeaders(File file, Map<String, ?> parserSettings) throws Exception {
        try (Reader reader = new FileReader(file, StandardCharsets.UTF_8);
             CSVParser parser = CsvParsing.format(file, parserSettings).parse(reader)) {
            return CsvParsing.headers(parser);
        }
    }

    public List<Map<String, Object>> sampleRows(File file, int maxRows) throws Exception {
        List<Map<String, Object>> rows = new ArrayList<>(maxRows);
        try (Reader reader = new FileReader(file, StandardCharsets.UTF_8);
             CSVParser parser = CsvParsing.format(file, null).parse(reader)) {
            List<String> headers = CsvParsing.headers(parser);
            int count = 0;
            for (CSVRecord record : parser) {
                if (count >= maxRows) break;
                Map<String, Object> map = new LinkedHashMap<>();
                for (int column = 0; column < headers.size(); column++) {
                    map.put(headers.get(column), CsvParsing.value(record, column));
                }
                rows.add(map);
                count++;
            }
        }
        return rows;
    }

    public int streamRows(File file, int skipRows, Consumer<Map<String, Object>> rowConsumer) throws Exception {
        return streamRows(file, skipRows, null, rowConsumer);
    }

    public int streamRows(File file, int skipRows, Map<String, ?> parserSettings, Consumer<Map<String, Object>> rowConsumer) throws Exception {
        int processed = 0;
        try (Reader reader = new FileReader(file, StandardCharsets.UTF_8);
             CSVParser parser = CsvParsing.format(file, parserSettings).parse(reader)) {
            List<String> headers = CsvParsing.headers(parser);
            int current = 0;
            for (CSVRecord record : parser) {
                if (current < skipRows) {
                    current++;
                    continue;
                }
                Map<String, Object> map = new LinkedHashMap<>();
                for (int column = 0; column < headers.size(); column++) {
                    map.put(headers.get(column), CsvParsing.value(record, column));
                }
                rowConsumer.accept(map);
                processed++;
                current++;
            }
        }
        return processed;
    }
}

