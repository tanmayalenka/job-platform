package com.example.jobplatform.common.dynamodb;

import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.*;

@DynamoDbBean
public class JobStatus {

    private String executionId;         // PK
    private String serviceId;           // SK
    private String jobId;               // definition ID (attribute)
    private String status;
    private Long recordsProcessed;
    private String s3Url;
    private String errorMessage;
    private String startedAt;
    private String completedAt;

    @DynamoDbPartitionKey
    @DynamoDbAttribute("executionId")
    public String getExecutionId() { return executionId; }
    public void setExecutionId(String v) { this.executionId = v; }

    @DynamoDbSortKey
    @DynamoDbAttribute("serviceId")
    public String getServiceId() { return serviceId; }
    public void setServiceId(String v) { this.serviceId = v; }

    @DynamoDbAttribute("jobId")
    public String getJobId() { return jobId; }
    public void setJobId(String v) { this.jobId = v; }

    public String getStatus() { return status; }
    public void setStatus(String v) { this.status = v; }

    public Long getRecordsProcessed() { return recordsProcessed; }
    public void setRecordsProcessed(Long v) { this.recordsProcessed = v; }

    public String getS3Url() { return s3Url; }
    public void setS3Url(String v) { this.s3Url = v; }

    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String v) { this.errorMessage = v; }

    public String getStartedAt() { return startedAt; }
    public void setStartedAt(String v) { this.startedAt = v; }

    public String getCompletedAt() { return completedAt; }
    public void setCompletedAt(String v) { this.completedAt = v; }
}