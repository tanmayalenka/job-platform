package com.example.jobplatform.service3.service;

import com.example.jobplatform.common.dynamodb.JobInput;
import com.example.jobplatform.common.dynamodb.JobInputRepository;
import com.example.jobplatform.common.dynamodb.JobStatus;
import com.example.jobplatform.common.dynamodb.JobStatusRepository;
import com.example.jobplatform.common.model.JobRequest;
import com.example.jobplatform.common.model.JobResponse;
import com.example.jobplatform.common.model.ServiceId;
import com.example.jobplatform.service3.client.S3CsvDownloader;
import com.example.jobplatform.service3.exception.Service3FailedException;
import com.example.jobplatform.service3.parser.CsvBatchParser;
import com.example.jobplatform.service3.repository.Staging2Writer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

@Service
public class Service3Orchestrator {

    private static final Logger log = LoggerFactory.getLogger(Service3Orchestrator.class);
    private static final ServiceId SERVICE = ServiceId.SERVICE_3;

    private final JobStatusRepository statusRepo;
    private final JobInputRepository inputRepo;
    private final S3CsvDownloader downloader;
    private final CsvBatchParser parser;
    private final Staging2Writer stagingWriter;
    private final int batchSize;

    public Service3Orchestrator(JobStatusRepository statusRepo,
                                JobInputRepository inputRepo,
                                S3CsvDownloader downloader,
                                CsvBatchParser parser,
                                Staging2Writer stagingWriter,
                                @Value("${service3.csv.batch-size:500}") int batchSize) {
        this.statusRepo = statusRepo;
        this.inputRepo = inputRepo;
        this.downloader = downloader;
        this.parser = parser;
        this.stagingWriter = stagingWriter;
        this.batchSize = batchSize;
    }

    public JobResponse process(JobRequest req) {
        validate(req);

        if (!req.includes(SERVICE)) {
            log.info("Skipping Service 3 — not in services list for {}", req.getExecutionId());
            return JobResponse.skipped(req, SERVICE, "Service 3 not selected");
        }

        String executionId = req.getExecutionId();
        String jobId = req.getJobId();

        // ---- Dependency check: Service 2 must be SUCCESS with a file ----
        Optional<JobStatus> s2 = statusRepo.find(executionId, ServiceId.SERVICE_2);
        String skipReason = dependencySkipReason(s2);
        if (skipReason != null) {
            log.info("Skipping Service 3 — {} (executionId={})", skipReason, executionId);
            statusRepo.markSkipped(executionId, jobId, SERVICE, skipReason);
            return JobResponse.skipped(req, SERVICE, skipReason);
        }

        String s3Url = s2.get().getS3Url();
        statusRepo.markRunning(executionId, jobId, SERVICE);

        try {
            long processed = run(executionId, jobId, req, s3Url);
            statusRepo.markSuccess(executionId, jobId, SERVICE, processed, s3Url);

            log.info("Service 3 SUCCESS executionId={} s3Url={} recordsProcessed={}",
                    executionId, s3Url, processed);

            JobResponse resp = JobResponse.success(req, SERVICE);
            resp.setRecordsProcessed(processed);
            resp.setS3Url(s3Url);
            return resp;

        } catch (Exception e) {
            log.error("Service 3 FAILED executionId={}: {}", executionId, e.getMessage(), e);
            statusRepo.markFailed(executionId, jobId, SERVICE, e.getMessage());
            throw new Service3FailedException("Service 3 failed: " + e.getMessage(), e);
        }
    }

    /** Returns a reason string if we should skip, or null if we should proceed. */
    private String dependencySkipReason(Optional<JobStatus> s2) {
        if (s2.isEmpty()) {
            return "Service 2 was not executed for this run";
        }
        JobStatus st = s2.get();
        if (!"SUCCESS".equals(st.getStatus())) {
            return "Service 2 status is " + st.getStatus() + ", not SUCCESS";
        }
        if (st.getS3Url() == null || st.getS3Url().isBlank()) {
            return "Service 2 SUCCESS but s3Url is empty";
        }
        return null;
    }

    private long run(String executionId, String jobId, JobRequest req, String s3Url) {
        JobInput input = inputRepo.find(jobId, SERVICE.value())
                .orElseThrow(() -> new IllegalStateException(
                        "No JobInput for jobId=" + jobId + ", serviceId=" + SERVICE.value()));

        String dateFrom = req.getDateFrom() != null ? req.getDateFrom() : input.getDateFrom();
        String dateTo   = req.getDateTo()   != null ? req.getDateTo()   : input.getDateTo();

        byte[] csvBytes = downloader.download(s3Url);

        stagingWriter.deleteByExecutionId(executionId);

        long total = parser.parseInBatches(csvBytes, batchSize,
                batch -> stagingWriter.insertBatch(executionId, jobId, batch));

        advanceDateRange(jobId, input, dateFrom, dateTo);
        return total;
    }

    private void advanceDateRange(String jobId, JobInput input, String dateFrom, String dateTo) {
        if (dateFrom == null || dateTo == null) {
            log.warn("Cannot advance date range for jobId={} (null from/to)", jobId);
            return;
        }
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