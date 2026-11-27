package com.example.jobplatform.trigger.dto;

public record TriggerJobResponse(
        String executionId,
        String executionArn,
        String jobId,
        String startedAt,
        String status) {}