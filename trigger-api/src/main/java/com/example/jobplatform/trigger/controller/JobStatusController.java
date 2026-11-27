package com.example.jobplatform.trigger.controller;

import com.example.jobplatform.trigger.dto.JobDefinitionResponse;
import com.example.jobplatform.trigger.dto.JobExecutionStatusResponse;
import com.example.jobplatform.trigger.service.JobStatusService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/jobs")
public class JobStatusController {

    private final JobStatusService statusService;

    public JobStatusController(JobStatusService statusService) {
        this.statusService = statusService;
    }

    /** All known job definitions (from JobInput). */
    @GetMapping
    public List<JobDefinitionResponse> listJobs() {
        return statusService.listJobs();
    }

    /** Single job definition. */
    @GetMapping("/{jobId}")
    public JobDefinitionResponse getJobDefinition(@PathVariable String jobId) {
        return statusService.getJobDefinition(jobId);
    }

    /** Status of a specific execution (per-service breakdown + overall). */
    @GetMapping("/executions/{executionId}")
    public JobExecutionStatusResponse getExecution(@PathVariable String executionId) {
        return statusService.getExecution(executionId);
    }
}