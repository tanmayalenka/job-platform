package com.example.jobplatform.notifier.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;
import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = true)
public class NotificationEvent {

    private String executionId;
    private String jobId;
    private List<String> services;
    private String notificationType;   // SUCCESS | FAILURE
    private Map<String, Object> error; // {Error, Cause} — failure only

    public String getExecutionId() { return executionId; }
    public void setExecutionId(String v) { this.executionId = v; }
    public String getJobId() { return jobId; }
    public void setJobId(String v) { this.jobId = v; }
    public List<String> getServices() { return services; }
    public void setServices(List<String> v) { this.services = v; }
    public String getNotificationType() { return notificationType; }
    public void setNotificationType(String v) { this.notificationType = v; }
    public Map<String, Object> getError() { return error; }
    public void setError(Map<String, Object> v) { this.error = v; }

    public boolean isFailure() {
        return "FAILURE".equalsIgnoreCase(notificationType);
    }
}