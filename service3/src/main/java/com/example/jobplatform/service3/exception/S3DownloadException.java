package com.example.jobplatform.service3.exception;

public class S3DownloadException extends RuntimeException {
    public S3DownloadException(String message) { super(message); }
    public S3DownloadException(String message, Throwable cause) { super(message, cause); }
}