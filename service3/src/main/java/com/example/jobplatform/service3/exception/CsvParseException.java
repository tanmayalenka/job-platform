package com.example.jobplatform.service3.exception;

public class CsvParseException extends RuntimeException {
    public CsvParseException(String message) { super(message); }
    public CsvParseException(String message, Throwable cause) { super(message, cause); }
}