package com.example.jobplatform.service2.client;

/**
 * One CSV download response, held in memory.
 * Bytes are the raw CSV body; contentType is the server-reported MIME type
 * (used to reject HTML/JSON error payloads returned with a 200 status).
 */
public record CsvDownloadResult(byte[] bytes, String contentType, String sourceFilename) {}