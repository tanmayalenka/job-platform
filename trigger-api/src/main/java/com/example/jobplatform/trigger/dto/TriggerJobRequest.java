package com.example.jobplatform.trigger.dto;

import java.util.List;

public class TriggerJobRequest {
    private String dateFrom;         // optional override; default = jobInput.dateFrom
    private String dateTo;
    private Long pageSize;           // optional override (Service 1)
    private List<String> services;   // optional; default = all
    private Boolean dryRun = false;  // if true, validate only, don't start

    // getters/setters omitted
    public String getDateFrom() { return dateFrom; }
    public void setDateFrom(String s) { this.dateFrom = s; }
    public String getDateTo() { return dateTo; }
    public void setDateTo(String s) { this.dateTo = s; }
    public Long getPageSize() { return pageSize; }
    public void setPageSize(Long n) { this.pageSize = n; }
    public List<String> getServices() { return services; }
    public void setServices(List<String> s) { this.services = s; }
    public Boolean getDryRun() { return dryRun; }
    public void setDryRun(Boolean b) { this.dryRun = b; }
}