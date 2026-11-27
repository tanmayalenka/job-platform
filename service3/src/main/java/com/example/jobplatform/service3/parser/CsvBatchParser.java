package com.example.jobplatform.service3.parser;

import com.example.jobplatform.service3.exception.CsvParseException;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Streams a CSV, invoking the consumer every {@code batchSize} rows.
 * Never holds more than {@code batchSize} rows in memory.
 */
@Component
public class CsvBatchParser {

    private static final Logger log = LoggerFactory.getLogger(CsvBatchParser.class);

    /**
     * @param csvBytes  raw CSV content (must include a header row)
     * @param batchSize rows per consumer invocation
     * @param consumer  called with each batch
     * @return total number of rows parsed
     */
    public long parseInBatches(byte[] csvBytes,
                               int batchSize,
                               Consumer<List<Map<String, String>>> consumer) {

        if (csvBytes == null || csvBytes.length == 0) {
            throw new CsvParseException("Cannot parse empty CSV");
        }
        if (batchSize <= 0) {
            throw new IllegalArgumentException("batchSize must be > 0");
        }

        Reader reader = new InputStreamReader(
                new ByteArrayInputStream(csvBytes), StandardCharsets.UTF_8);

        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .setIgnoreEmptyLines(true)
                .setTrim(true)
                .setIgnoreSurroundingSpaces(true)
                .build();

        long total = 0;
        List<Map<String, String>> buffer = new ArrayList<>(batchSize);
        try (CSVParser parser = format.parse(reader)) {
            List<String> headers = parser.getHeaderNames();
            if (headers == null || headers.isEmpty()) {
                throw new CsvParseException("CSV has no header row");
            }
            log.debug("CSV headers: {}", headers);

            for (CSVRecord record : parser) {
                // Preserve order using LinkedHashMap for deterministic JSON
                Map<String, String> row = new LinkedHashMap<>();
                for (String h : headers) {
                    row.put(h, record.get(h));
                }
                buffer.add(row);

                if (buffer.size() >= batchSize) {
                    consumer.accept(buffer);
                    total += buffer.size();
                    buffer = new ArrayList<>(batchSize);
                }
            }
            if (!buffer.isEmpty()) {
                consumer.accept(buffer);
                total += buffer.size();
            }
        } catch (IOException e) {
            throw new CsvParseException("Error reading CSV stream", e);
        }

        log.info("CSV parsed: totalRows={} batchSize={}", total, batchSize);
        return total;
    }
}