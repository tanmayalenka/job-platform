package com.example.jobplatform.common.dynamodb;

import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.*;

@DynamoDbBean
public class JobInput {

    private String jobId;         // PK
    private String serviceId;     // SK
    private String dateFrom;
    private String dateTo;
    private Long pageSize;        // used by SERVICE_1 only
    private String updatedAt;

    @DynamoDbPartitionKey
    @DynamoDbAttribute("jobId")
    public String getJobId() { return jobId; }
    public void setJobId(String v) { this.jobId = v; }

    @DynamoDbSortKey
    @DynamoDbAttribute("serviceId")
    public String getServiceId() { return serviceId; }
    public void setServiceId(String v) { this.serviceId = v; }

    public String getDateFrom() { return dateFrom; }
    public void setDateFrom(String v) { this.dateFrom = v; }

    public String getDateTo() { return dateTo; }
    public void setDateTo(String v) { this.dateTo = v; }

    public Long getPageSize() { return pageSize; }
    public void setPageSize(Long v) { this.pageSize = v; }

    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String v) { this.updatedAt = v; }
}