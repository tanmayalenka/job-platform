package com.example.jobplatform.common.model;

public class JobResponse {

    private String executionId;
    private String jobId;
    private String serviceId;
    private String status;
    private Long recordsProcessed;
    private String s3Url;
    private String message;

    public static JobResponse success(JobRequest req, ServiceId svc) {
        JobResponse r = new JobResponse();
        r.executionId = req.getExecutionId();
        r.jobId = req.getJobId();
        r.serviceId = svc.value();
        r.status = JobStatusEnum.SUCCESS.name();
        return r;
    }

    public static JobResponse failed(JobRequest req, ServiceId svc, String message) {
        JobResponse r = new JobResponse();
        r.executionId = req.getExecutionId();
        r.jobId = req.getJobId();
        r.serviceId = svc.value();
        r.status = JobStatusEnum.FAILED.name();
        r.message = message;
        return r;
    }

    public static JobResponse skipped(JobRequest req, ServiceId svc, String message) {
        JobResponse r = new JobResponse();
        r.executionId = req.getExecutionId();
        r.jobId = req.getJobId();
        r.serviceId = svc.value();
        r.status = JobStatusEnum.SKIPPED.name();
        r.message = message;
        return r;
    }

    // getters / setters
    public String getExecutionId() { return executionId; }
    public void setExecutionId(String v) { this.executionId = v; }
    public String getJobId() { return jobId; }
    public void setJobId(String v) { this.jobId = v; }
    public String getServiceId() { return serviceId; }
    public void setServiceId(String v) { this.serviceId = v; }
    public String getStatus() { return status; }
    public void setStatus(String v) { this.status = v; }
    public Long getRecordsProcessed() { return recordsProcessed; }
    public void setRecordsProcessed(Long v) { this.recordsProcessed = v; }
    public String getS3Url() { return s3Url; }
    public void setS3Url(String v) { this.s3Url = v; }
    public String getMessage() { return message; }
    public void setMessage(String v) { this.message = v; }
}