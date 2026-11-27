package com.example.jobplatform.service2.service;

import com.example.jobplatform.common.dynamodb.JobInput;
import com.example.jobplatform.common.dynamodb.JobInputRepository;
import com.example.jobplatform.common.dynamodb.JobStatusRepository;
import com.example.jobplatform.common.model.JobRequest;
import com.example.jobplatform.common.model.JobResponse;
import com.example.jobplatform.common.model.ServiceId;
import com.example.jobplatform.common.secrets.ApiCredentials;
import com.example.jobplatform.common.secrets.ApiCredentialsService;
import com.example.jobplatform.service2.client.CsvApiClient;
import com.example.jobplatform.service2.client.CsvDownloadResult;
import com.example.jobplatform.service2.exception.Service2FailedException;
import com.example.jobplatform.service2.repository.S3Uploader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

@Service
public class Service2Orchestrator {

    private static final Logger log = LoggerFactory.getLogger(Service2Orchestrator.class);
    private static final ServiceId SERVICE = ServiceId.SERVICE_2;

    private final JobStatusRepository statusRepo;
    private final JobInputRepository inputRepo;
    private final ApiCredentialsService credentialsService;
    private final CsvApiClient apiClient;
    private final S3Uploader uploader;
    private final String apiSecretName;

    public Service2Orchestrator(JobStatusRepository statusRepo,
                                JobInputRepository inputRepo,
                                ApiCredentialsService credentialsService,
                                CsvApiClient apiClient,
                                S3Uploader uploader,
                                @Value("${service2.api.secret-name}") String apiSecretName) {
        this.statusRepo = statusRepo;
        this.inputRepo = inputRepo;
        this.credentialsService = credentialsService;
        this.apiClient = apiClient;
        this.uploader = uploader;
        this.apiSecretName = apiSecretName;
    }

    public JobResponse process(JobRequest req) {
        validate(req);

        if (!req.includes(SERVICE)) {
            log.info("Skipping Service 2 — not in services list for {}", req.getExecutionId());
            return JobResponse.skipped(req, SERVICE, "Service 2 not selected");
        }

        String executionId = req.getExecutionId();
        String jobId = req.getJobId();

        statusRepo.markRunning(executionId, jobId, SERVICE);

        try {
            String s3Url = run(executionId, jobId, req);
            statusRepo.markSuccess(executionId, jobId, SERVICE, null, s3Url);

            log.info("Service 2 SUCCESS executionId={} s3Url={}", executionId, s3Url);
            JobResponse resp = JobResponse.success(req, SERVICE);
            resp.setS3Url(s3Url);
            return resp;

        } catch (Exception e) {
            log.error("Service 2 FAILED executionId={}: {}", executionId, e.getMessage(), e);
            statusRepo.markFailed(executionId, jobId, SERVICE, e.getMessage());
            throw new Service2FailedException("Service 2 failed: " + e.getMessage(), e);
        }
    }

    private String run(String executionId, String jobId, JobRequest req) {
        JobInput input = inputRepo.find(jobId, SERVICE.value())
                .orElseThrow(() -> new IllegalStateException(
                        "No JobInput for jobId=" + jobId + ", serviceId=" + SERVICE.value()));

        String dateFrom = req.getDateFrom() != null ? req.getDateFrom() : input.getDateFrom();
        String dateTo   = req.getDateTo()   != null ? req.getDateTo()   : input.getDateTo();

        if (dateFrom == null || dateTo == null) {
            throw new IllegalStateException(
                    "dateFrom/dateTo missing for jobId=" + jobId + " serviceId=" + SERVICE.value());
        }

        ApiCredentials creds = credentialsService.load(apiSecretName);

        log.info("Downloading CSV: jobId={} executionId={} range={}..{}",
                jobId, executionId, dateFrom, dateTo);

        CsvDownloadResult csv = apiClient.download(
                creds.endpoint(), creds.authKey(), dateFrom, dateTo);

        LocalDate partition = parseDate(dateTo);
        String s3Url = uploader.upload(jobId, executionId, partition, csv.bytes());

        advanceDateRange(jobId, input, dateFrom, dateTo);
        return s3Url;
    }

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

    private LocalDate parseDate(String s) {
        try {
            return LocalDate.parse(s);
        } catch (DateTimeParseException e) {
            log.warn("Cannot parse date '{}', defaulting to today", s);
            return LocalDate.now();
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