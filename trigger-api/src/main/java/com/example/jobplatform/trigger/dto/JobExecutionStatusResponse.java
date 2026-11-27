package com.example.jobplatform.trigger.dto;

import java.util.List;

public record JobExecutionStatusResponse(
        String executionId,
        String jobId,
        String overallStatus,     // SUCCESS / FAILED / RUNNING / PARTIAL
        String startedAt,
        String completedAt,
        List<ServiceStatus> services) {

    public record ServiceStatus(
            String serviceId,
            String status,
            Long recordsProcessed,
            String s3Url,
            String errorMessage,
            String startedAt,
            String completedAt) {}
}