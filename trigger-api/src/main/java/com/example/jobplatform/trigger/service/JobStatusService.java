package com.example.jobplatform.trigger.service;

import com.example.jobplatform.common.dynamodb.JobInput;
import com.example.jobplatform.common.dynamodb.JobInputRepository;
import com.example.jobplatform.common.dynamodb.JobStatus;
import com.example.jobplatform.common.dynamodb.JobStatusRepository;
import com.example.jobplatform.trigger.dto.JobDefinitionResponse;
import com.example.jobplatform.trigger.dto.JobExecutionStatusResponse;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class JobStatusService {

    private final JobStatusRepository statusRepo;
    private final JobInputRepository inputRepo;

    public JobStatusService(JobStatusRepository statusRepo, JobInputRepository inputRepo) {
        this.statusRepo = statusRepo;
        this.inputRepo = inputRepo;
    }

    public JobExecutionStatusResponse getExecution(String executionId) {
        List<JobStatus> rows = statusRepo.findAllByExecution(executionId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Unknown executionId: " + executionId);
        }

        String jobId = rows.get(0).getJobId();

        List<JobExecutionStatusResponse.ServiceStatus> svc = rows.stream()
                .sorted(Comparator.comparing(JobStatus::getServiceId))
                .map(s -> new JobExecutionStatusResponse.ServiceStatus(
                        s.getServiceId(), s.getStatus(),
                        s.getRecordsProcessed(), s.getS3Url(), s.getErrorMessage(),
                        s.getStartedAt(), s.getCompletedAt()))
                .collect(Collectors.toList());

        String overall = aggregate(rows);
        String started = rows.stream().map(JobStatus::getStartedAt)
                .filter(Objects::nonNull).min(String::compareTo).orElse(null);
        String completed = rows.stream().map(JobStatus::getCompletedAt)
                .filter(Objects::nonNull).max(String::compareTo).orElse(null);

        return new JobExecutionStatusResponse(executionId, jobId, overall,
                started, completed, svc);
    }

    private String aggregate(List<JobStatus> rows) {
        boolean anyFailed  = rows.stream().anyMatch(r -> "FAILED".equals(r.getStatus()));
        boolean anyRunning = rows.stream().anyMatch(r -> "RUNNING".equals(r.getStatus())
                || "PENDING".equals(r.getStatus()));
        if (anyFailed)  return "FAILED";
        if (anyRunning) return "RUNNING";
        return "SUCCESS";
    }

    public List<JobDefinitionResponse> listJobs() {
        Map<String, List<JobInput>> grouped = inputRepo.scanAll().stream()
                .collect(Collectors.groupingBy(JobInput::getJobId));

        return grouped.entrySet().stream()
                .map(e -> {
                    JobInput first = e.getValue().get(0);
                    List<String> svc = e.getValue().stream()
                            .map(JobInput::getServiceId).sorted().toList();
                    return new JobDefinitionResponse(
                            e.getKey(), svc, first.getDateFrom(),
                            first.getDateTo(), first.getPageSize(), first.getUpdatedAt());
                })
                .sorted(Comparator.comparing(JobDefinitionResponse::jobId))
                .toList();
    }

    public JobDefinitionResponse getJobDefinition(String jobId) {
        List<JobInput> rows = inputRepo.findAllByJobId(jobId);
        if (rows.isEmpty()) throw new IllegalArgumentException("Unknown jobId: " + jobId);
        JobInput first = rows.get(0);
        return new JobDefinitionResponse(jobId,
                rows.stream().map(JobInput::getServiceId).sorted().toList(),
                first.getDateFrom(), first.getDateTo(),
                first.getPageSize(), first.getUpdatedAt());
    }
}