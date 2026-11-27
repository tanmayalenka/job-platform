package com.example.jobplatform.notifier.model;

public record ServiceSummary(
        String serviceId,
        String status,             // SUCCESS | FAILED | SKIPPED | RUNNING | NOT_STARTED | NOT_SELECTED
        Long recordsProcessed,
        String s3Url,
        String errorMessage,
        String startedAt,
        String completedAt) {
}