package com.example.jobplatform.service4.service;

import com.example.jobplatform.common.dynamodb.JobStatus;
import com.example.jobplatform.common.dynamodb.JobStatusRepository;
import com.example.jobplatform.common.model.JobRequest;
import com.example.jobplatform.common.model.JobResponse;
import com.example.jobplatform.common.model.ServiceId;
import com.example.jobplatform.service4.exception.Service4FailedException;
import com.example.jobplatform.service4.repository.PromoteRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class Service4Orchestrator {

    private static final Logger log = LoggerFactory.getLogger(Service4Orchestrator.class);
    private static final ServiceId SERVICE = ServiceId.SERVICE_4;

    private final JobStatusRepository statusRepo;
    private final PromoteRepository promoteRepo;

    public Service4Orchestrator(JobStatusRepository statusRepo,
                                PromoteRepository promoteRepo) {
        this.statusRepo = statusRepo;
        this.promoteRepo = promoteRepo;
    }

    public JobResponse process(JobRequest req) {
        validate(req);

        if (!req.includes(SERVICE)) {
            log.info("Skipping Service 4 — not in services list for {}", req.getExecutionId());
            return JobResponse.skipped(req, SERVICE, "Service 4 not selected");
        }

        String executionId = req.getExecutionId();
        String jobId = req.getJobId();

        // ---- Dependency check: Service 3 must be SUCCESS ----
        Optional<JobStatus> s3 = statusRepo.find(executionId, ServiceId.SERVICE_3);
        String skipReason = dependencySkipReason(s3);
        if (skipReason != null) {
            log.info("Skipping Service 4 — {} (executionId={})", skipReason, executionId);
            statusRepo.markSkipped(executionId, jobId, SERVICE, skipReason);
            return JobResponse.skipped(req, SERVICE, skipReason);
        }

        statusRepo.markRunning(executionId, jobId, SERVICE);

        try {
            int promoted = promoteRepo.promoteAndCleanup(executionId);

            statusRepo.markSuccess(executionId, jobId, SERVICE, (long) promoted, null);

            log.info("Service 4 SUCCESS executionId={} recordsPromoted={}",
                    executionId, promoted);

            JobResponse resp = JobResponse.success(req, SERVICE);
            resp.setRecordsProcessed((long) promoted);
            return resp;

        } catch (Exception e) {
            log.error("Service 4 FAILED executionId={}: {}", executionId, e.getMessage(), e);
            statusRepo.markFailed(executionId, jobId, SERVICE, e.getMessage());
            throw new Service4FailedException("Service 4 failed: " + e.getMessage(), e);
        }
    }

    private String dependencySkipReason(Optional<JobStatus> s3) {
        if (s3.isEmpty()) {
            return "Service 3 was not executed for this run";
        }
        JobStatus st = s3.get();
        if (!"SUCCESS".equals(st.getStatus())) {
            return "Service 3 status is " + st.getStatus() + ", not SUCCESS";
        }
        return null;
    }

    private void validate(JobRequest req) {
        if (req == null) throw new IllegalArgumentException("JobRequest is null");
        if (req.getExecutionId() == null || req.getExecutionId().isBlank())
            throw new IllegalArgumentException("executionId is required");
        if (req.getJobId() == null || req.getJobId().isBlank())
            throw new IllegalArgumentException("jobId is required");
    }
}