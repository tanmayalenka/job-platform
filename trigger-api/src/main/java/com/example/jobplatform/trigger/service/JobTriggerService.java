package com.example.jobplatform.trigger.service;

import com.example.jobplatform.common.dynamodb.JobInput;
import com.example.jobplatform.common.dynamodb.JobInputRepository;
import com.example.jobplatform.trigger.dto.TriggerJobRequest;
import com.example.jobplatform.trigger.dto.TriggerJobResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.sfn.SfnClient;
import software.amazon.awssdk.services.sfn.model.StartExecutionRequest;
import software.amazon.awssdk.services.sfn.model.StartExecutionResponse;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@Service
public class JobTriggerService {

    private static final List<String> ALL_SERVICES =
            List.of("SERVICE_1", "SERVICE_2", "SERVICE_3", "SERVICE_4");

    private final JobInputRepository jobInputRepo;
    private final SfnClient sfnClient;
    private final ObjectMapper mapper = new ObjectMapper();

    @Value("${aws.sfn.state-machine-arn}")
    private String stateMachineArn;

    public JobTriggerService(JobInputRepository jobInputRepo, SfnClient sfnClient) {
        this.jobInputRepo = jobInputRepo;
        this.sfnClient = sfnClient;
    }

    public TriggerJobResponse trigger(String jobId, TriggerJobRequest req) {
        List<JobInput> defs = jobInputRepo.findAllByJobId(jobId);
        if (defs.isEmpty()) {
            throw new IllegalArgumentException("Unknown jobId: " + jobId);
        }

        List<String> services = resolveServices(req.getServices());
        validateDependencies(services);

        JobInput first = defs.get(0);
        String dateFrom = req.getDateFrom() != null ? req.getDateFrom() : first.getDateFrom();
        String dateTo   = req.getDateTo()   != null ? req.getDateTo()   : first.getDateTo();
        Long   pageSize = req.getPageSize() != null ? req.getPageSize() : first.getPageSize();

        String executionId = jobId + "-"
                + (dateTo != null ? dateTo : LocalDate.now())
                + "-" + UUID.randomUUID().toString().substring(0, 8);

        if (Boolean.TRUE.equals(req.getDryRun())) {
            return new TriggerJobResponse(executionId, null, jobId,
                    Instant.now().toString(), "DRY_RUN");
        }

        Map<String, Object> input = new LinkedHashMap<>();
        input.put("executionId", executionId);
        input.put("jobId", jobId);
        input.put("dateFrom", dateFrom);
        input.put("dateTo", dateTo);
        input.put("pageSize", pageSize);
        input.put("services", services);

        try {
            StartExecutionResponse resp = sfnClient.startExecution(
                    StartExecutionRequest.builder()
                            .stateMachineArn(stateMachineArn)
                            .name(executionId)
                            .input(mapper.writeValueAsString(input))
                            .build());

            return new TriggerJobResponse(executionId, resp.executionArn(), jobId,
                    Instant.now().toString(), "STARTED");
        } catch (Exception e) {
            throw new RuntimeException("Failed to start execution: " + e.getMessage(), e);
        }
    }

    private List<String> resolveServices(List<String> requested) {
        if (requested == null || requested.isEmpty()) return ALL_SERVICES;
        for (String s : requested) {
            if (!ALL_SERVICES.contains(s)) {
                throw new IllegalArgumentException("Unknown service: " + s);
            }
        }
        return requested;
    }

    /** S3 must precede S4; S2 must precede S3; S1 is independent. */
    private void validateDependencies(List<String> services) {
        if (services.contains("SERVICE_4") && !services.contains("SERVICE_3")) {
            throw new IllegalArgumentException("SERVICE_4 requires SERVICE_3");
        }
        if (services.contains("SERVICE_3") && !services.contains("SERVICE_2")) {
            throw new IllegalArgumentException("SERVICE_3 requires SERVICE_2");
        }
    }
}