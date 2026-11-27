package com.example.jobplatform.trigger.dto;

public record JobDefinitionResponse(
        String jobId,
        java.util.List<String> services,
        String dateFrom,
        String dateTo,
        Long pageSize,
        String updatedAt) {}