package com.example.jobplatform.common.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * The single payload Services 1–4 consume (from Step Functions).
 * Fields:
 *   executionId — this specific run
 *   jobId       — job definition ID
 *   dateFrom/dateTo — ISO dates
 *   pageSize    — used by Service 1 only
 *   services    — the subset of services selected for this run
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class JobRequest {

    private String executionId;
    private String jobId;
    private String dateFrom;
    private String dateTo;
    private Long pageSize;
    private List<String> services;

    public JobRequest() {}

    // getters / setters
    public String getExecutionId() { return executionId; }
    public void setExecutionId(String v) { this.executionId = v; }
    public String getJobId() { return jobId; }
    public void setJobId(String v) { this.jobId = v; }
    public String getDateFrom() { return dateFrom; }
    public void setDateFrom(String v) { this.dateFrom = v; }
    public String getDateTo() { return dateTo; }
    public void setDateTo(String v) { this.dateTo = v; }
    public Long getPageSize() { return pageSize; }
    public void setPageSize(Long v) { this.pageSize = v; }
    public List<String> getServices() { return services; }
    public void setServices(List<String> v) { this.services = v; }

    public boolean includes(ServiceId id) {
        return services == null || services.isEmpty() || services.contains(id.value());
    }
}