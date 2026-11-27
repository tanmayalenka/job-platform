package com.example.jobplatform.service2.exception;

public class CsvDownloadException extends RuntimeException {
    public CsvDownloadException(String message) { super(message); }
    public CsvDownloadException(String message, Throwable cause) { super(message, cause); }
}