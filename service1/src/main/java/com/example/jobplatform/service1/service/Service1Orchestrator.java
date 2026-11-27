package com.example.jobplatform.service1.service;

import com.example.jobplatform.common.dynamodb.JobInput;
import com.example.jobplatform.common.dynamodb.JobInputRepository;
import com.example.jobplatform.common.dynamodb.JobStatusRepository;
import com.example.jobplatform.common.model.JobRequest;
import com.example.jobplatform.common.model.JobResponse;
import com.example.jobplatform.common.model.JobStatusEnum;
import com.example.jobplatform.common.model.ServiceId;
import com.example.jobplatform.common.secrets.ApiCredentials;
import com.example.jobplatform.common.secrets.ApiCredentialsService;
import com.example.jobplatform.service1.client.ApiPage;
import com.example.jobplatform.service1.client.ExternalApiClient;
import com.example.jobplatform.service1.exception.Service1FailedException;
import com.example.jobplatform.service1.repository.StagingWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

@Service
public class Service1Orchestrator {

    private static final Logger log = LoggerFactory.getLogger(Service1Orchestrator.class);
    private static final ServiceId SERVICE = ServiceId.SERVICE_1;

    private final JobStatusRepository statusRepo;
    private final JobInputRepository inputRepo;
    private final ApiCredentialsService credentialsService;
    private final ExternalApiClient apiClient;
    private final StagingWriter stagingWriter;
    private final String apiSecretName;

    public Service1Orchestrator(JobStatusRepository statusRepo,
                                JobInputRepository inputRepo,
                                ApiCredentialsService credentialsService,
                                ExternalApiClient apiClient,
                                StagingWriter stagingWriter,
                                @Value("${service1.api.secret-name}") String apiSecretName) {
        this.statusRepo = statusRepo;
        this.inputRepo = inputRepo;
        this.credentialsService = credentialsService;
        this.apiClient = apiClient;
        this.stagingWriter = stagingWriter;
        this.apiSecretName = apiSecretName;
    }

    public JobResponse process(JobRequest req) {
        validate(req);

        if (!req.includes(SERVICE)) {
            log.info("Skipping Service 1 — not in services list for {}", req.getExecutionId());
            return JobResponse.skipped(req, SERVICE, "Service 1 not selected");
        }

        String executionId = req.getExecutionId();
        String jobId = req.getJobId();

        statusRepo.markRunning(executionId, jobId, SERVICE);

        try {
            long processed = run(executionId, jobId, req);
            statusRepo.markSuccess(executionId, jobId, SERVICE, processed, null);

            log.info("Service 1 SUCCESS executionId={} recordsProcessed={}",
                    executionId, processed);
            JobResponse resp = JobResponse.success(req, SERVICE);
            resp.setRecordsProcessed(processed);
            return resp;

        } catch (Exception e) {
            log.error("Service 1 FAILED executionId={}: {}", executionId, e.getMessage(), e);
            statusRepo.markFailed(executionId, jobId, SERVICE, e.getMessage());
            throw new Service1FailedException("Service 1 failed: " + e.getMessage(), e);
        }
    }

    private long run(String executionId, String jobId, JobRequest req) {
        JobInput input = inputRepo.find(jobId, SERVICE.value())
                .orElseThrow(() -> new IllegalStateException(
                        "No JobInput for jobId=" + jobId + ", serviceId=" + SERVICE.value()));

        String dateFrom = req.getDateFrom() != null ? req.getDateFrom() : input.getDateFrom();
        String dateTo   = req.getDateTo()   != null ? req.getDateTo()   : input.getDateTo();
        long   pageSize = req.getPageSize() != null ? req.getPageSize()
                : Optional.ofNullable(input.getPageSize()).orElse(500L);

        ApiCredentials creds = credentialsService.load(apiSecretName);
        stagingWriter.deleteByExecutionId(executionId);

        int offset = 0;
        String pageToken = null;
        long totalProcessed = 0;
        int pageCount = 0;

        while (true) {
            ApiPage page = apiClient.fetchPage(
                    creds.endpoint(), creds.authKey(),
                    dateFrom, dateTo, (int) pageSize, pageToken, offset);

            if (page.items() == null || page.items().isEmpty()) {
                log.info("Empty page — stopping. executionId={} pages={} total={}",
                        executionId, pageCount, totalProcessed);
                break;
            }

            stagingWriter.insertBatch(executionId, jobId, page.items());
            totalProcessed += page.items().size();
            pageCount++;

            if (page.nextPageToken() != null && !page.nextPageToken().isBlank()) {
                pageToken = page.nextPageToken();
            } else if (page.items().size() >= pageSize) {
                offset += page.items().size();
            } else {
                break;   // last partial page
            }
        }

        advanceDateRange(jobId, input, dateFrom, dateTo);
        return totalProcessed;
    }

    /**
     * Advance window after a successful run:
     *   newFrom = oldTo
     *   newTo   = oldTo + (oldTo - oldFrom)      (minimum 1 day)
     */
    private void advanceDateRange(String jobId, JobInput input, String dateFrom, String dateTo) {
        try {
            LocalDate from = LocalDate.parse(dateFrom);
            LocalDate to   = LocalDate.parse(dateTo);
            long width = Math.max(1, ChronoUnit.DAYS.between(from, to));
            LocalDate newFrom = to;
            LocalDate newTo   = to.plusDays(width);

            inputRepo.updateDateRange(jobId, SERVICE.value(),
                    newFrom.toString(), newTo.toString());

            log.info("Advanced date range for jobId={} {}..{} → {}..{}",
                    jobId, dateFrom, dateTo, newFrom, newTo);
        } catch (Exception e) {
            log.warn("Could not advance date range for jobId={}: {}", jobId, e.getMessage());
        }
    }

    private void validate(JobRequest req) {
        if (req == null) throw new IllegalArgumentException("JobRequest is null");
        if (req.getExecutionId() == null || req.getExecutionId().isBlank())
            throw new IllegalArgumentException("executionId is required");
        if (req.getJobId() == null || req.getJobId().isBlank())
            throw new IllegalArgumentException("jobId is required");
    }
}